import os
import subprocess
import sys

# 用法：py -3.9 scripts/verify_stat.py [user_id]，默认 demo=1
UID = int(sys.argv[1]) if len(sys.argv) > 1 else int(os.environ.get("VERIFY_UID", "1"))


def mysql(sql):
    out = subprocess.run(["docker", "exec", "study-mysql", "mysql", "-uroot", "-proot123",
                          "study_helper", "-N", "-e", sql], capture_output=True, text=True)
    return out.stdout.strip()

def redis(*args):
    return subprocess.run(["docker", "exec", "study-redis", "redis-cli", *args],
                          capture_output=True, text=True).stdout.strip()

today = mysql("SELECT DATE_FORMAT(NOW(),'%Y%m%d')").strip()
key = f"stat:answer:{UID}:{today}"

db_total = int(mysql(f"SELECT COUNT(*) FROM user_answer_record WHERE user_id={UID} "
                     "AND create_time >= CURDATE() AND create_time < CURDATE() + INTERVAL 1 DAY").strip() or 0)
r_total = int(redis("HGET", key, "t") or 0)

print(f"user_id={UID} mysql={db_total} redis={r_total} diff={db_total - r_total}")
print("checkin bit:", redis("GETBIT", f"stat:checkin:{UID}:" + today[:6], str(int(today[6:]) - 1)))

sys.exit(0 if db_total == r_total else 1)