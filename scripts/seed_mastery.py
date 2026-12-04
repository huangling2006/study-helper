"""为掌握度/报告准备可用的答题数据（走答题接口，保证 Redis 计数与错题本同时一致）。

目标：每个知识点至少 3 条作答记录，覆盖全部 20 个知识点（共 60 条）。
正确率按知识点序号做确定性分布（3/3、2/3、1/3、0/3 循环），保证 Top5 有稳定排序、可复现。

用法：
    python scripts/seed_mastery.py            # 幂等：每个知识点都够 3 条就跳过
    python scripts/seed_mastery.py --force    # 强制再答一轮（会重复累加样本）
"""
import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.request

import pymysql

BASE = os.environ.get("APP_BASE", "http://localhost:8080")
DB = dict(
    host="127.0.0.1",
    port=int(os.environ.get("DB_PORT", "3307")),
    user="root",
    password=os.environ.get("DB_PASSWORD", "root123"),
    database="study_helper",
    charset="utf8mb4",
)
PER_KP = 3          # 每个知识点取几道题（= 几条作答记录）
HALF_LIFE_DAYS = 14


def call(method, path, token=None, body=None, timeout=20):
    data = None
    headers = {}
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "ignore")
        try:
            return e.code, json.loads(raw)
        except ValueError:
            return e.code, {"raw": raw}


def need(step, status, js):
    if status >= 400:
        print("[FAIL] %s: HTTP %s %s" % (step, status, json.dumps(js, ensure_ascii=False)[:400]))
        sys.exit(1)


def db():
    return pymysql.connect(**DB)


def login(username, password):
    call("POST", "/api/user/register", body={"username": username, "password": password})
    st, js = call("POST", "/api/user/login", body={"username": username, "password": password})
    need("登录", st, js)
    d = js["data"]
    print("登录成功 userId=%s username=%s" % (d["userId"], d["username"]))
    return d["token"], d["userId"]


def kp_questions():
    """知识点 -> 该知识点下的题目 id 列表（按 id 升序，保证可复现）"""
    conn = db()
    try:
        with conn.cursor() as cur:
            cur.execute("""
                SELECT qk.kp_id, kp.name, qk.question_id
                FROM question_knowledge_point qk
                JOIN knowledge_point kp ON kp.id = qk.kp_id
                ORDER BY qk.kp_id, qk.question_id
            """)
            out = {}
            for kp_id, name, qid in cur.fetchall():
                out.setdefault(kp_id, {"name": name, "qids": []})["qids"].append(qid)
            return out
    finally:
        conn.close()


def answers_of(qids):
    conn = db()
    try:
        with conn.cursor() as cur:
            marks = ",".join(["%s"] * len(qids))
            cur.execute("SELECT id, answer FROM question WHERE id IN (%s)" % marks, qids)
            return {r[0]: r[1].strip().upper() for r in cur.fetchall()}
    finally:
        conn.close()


def wrong_letter(answer):
    for c in "ABCD":
        if c != answer:
            return c
    return "A"


def existing_counts(user_id):
    conn = db()
    try:
        with conn.cursor() as cur:
            cur.execute("""
                SELECT qk.kp_id, COUNT(*)
                FROM user_answer_record r
                JOIN question_knowledge_point qk ON qk.question_id = r.question_id
                WHERE r.user_id = %s
                GROUP BY qk.kp_id
            """, (user_id,))
            return dict(cur.fetchall())
    finally:
        conn.close()


def mastery_preview(user_id):
    """按后端同一公式算一遍期望值，供 Java 实现对照"""
    conn = db()
    try:
        with conn.cursor() as cur:
            cur.execute("""
                SELECT kp.id, kp.name, r.is_correct, r.create_time
                FROM user_answer_record r
                JOIN question_knowledge_point qk ON qk.question_id = r.question_id
                JOIN knowledge_point kp ON kp.id = qk.kp_id
                WHERE r.user_id = %s
                ORDER BY kp.id, r.create_time
            """, (user_id,))
            rows = cur.fetchall()
    finally:
        conn.close()

    from datetime import datetime
    now = datetime.now()
    bucket = {}
    for kp_id, name, ok, ts in rows:
        b = bucket.setdefault(kp_id, {"name": name, "w": 0.0, "wc": 0.0, "n": 0})
        days = (now - ts).total_seconds() / 86400.0
        w = 2 ** (-days / HALF_LIFE_DAYS)
        b["w"] += w
        b["wc"] += w * (1 if ok else 0)
        b["n"] += 1

    res = []
    for kp_id, b in bucket.items():
        if b["n"] < 3:
            continue
        res.append((b["n"], 1 - (b["wc"] / b["w"] if b["w"] else 0), kp_id, b["name"], b["wc"] / b["w"] if b["w"] else 0))
    res.sort(key=lambda x: (-x[1], x[2]))
    return res


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--user", default="demo")
    ap.add_argument("--password", default="demo12345")
    ap.add_argument("--force", action="store_true")
    args = ap.parse_args()

    token, uid = login(args.user, args.password)
    kps = kp_questions()
    print("知识点 %d 个，题目关联 %d 条" % (len(kps), sum(len(v["qids"]) for v in kps.values())))

    counts = existing_counts(uid)
    short = [k for k in kps if counts.get(k, 0) < PER_KP]
    if not short and not args.force:
        print("每个知识点都已 >= %d 条样本，跳过答题（--force 可强制再答一轮）" % PER_KP)
    else:
        print("需要补样本的知识点：%d 个" % len(short))
        total = 0
        for idx, kp_id in enumerate(sorted(short)):
            qids = kps[kp_id]["qids"][:PER_KP]
            if len(qids) < PER_KP:
                print("[SKIP] 知识点 %s 题量不足 %d" % (kps[kp_id]["name"], PER_KP))
                continue
            ans = answers_of(qids)
            # 正确率按知识点序号循环：3/3、2/3、1/3、0/3
            correct_need = PER_KP - (idx % 4)
            for j, qid in enumerate(qids):
                real = ans[qid]
                mine = real if j < correct_need else wrong_letter(real)
                st, js = call("POST", "/api/answer/submit", token=token,
                              body={"questionId": qid, "userAnswer": mine})
                need("提交第 %s 题" % qid, st, js)
                total += 1
                time.sleep(0.1)
            print("  %-28s 3 题，答对 %d" % (kps[kp_id]["name"], correct_need))
        print("本次提交 %d 条作答" % total)

    print("\n===== 每个知识点的样本数与期望掌握度（衰减公式：2^(-Δt/14 天)） =====")
    prev = mastery_preview(uid)
    for n, weakness, kp_id, name, mastery in prev:
        print("  kp_id=%-3d %-28s n=%d mastery=%.4f" % (kp_id, name, n, mastery))
    print("\nTop5（按 1-mastery 降序，样本>=3）：")
    for n, weakness, kp_id, name, mastery in prev[:5]:
        print("  %-28s mastery=%.4f" % (name, mastery))
    print("\nUSER_ID=%s" % uid)


if __name__ == "__main__":
    main()
