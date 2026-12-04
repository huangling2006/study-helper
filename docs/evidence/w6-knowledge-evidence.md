# W6 知识点维度与掌握度：实现与验证证据

> 结论：报告里 `weakPoints` / `practiceQuestionIds` / `overall` 三项全部由后端计算，两次生成的这两部分逐字节一致；`causes` / `suggestions` 由模型生成，允许不同。旧报告（无 `mastery` 字段）读取时自动补齐，不报错。

## 1. 表结构与打标

- 新增 `knowledge_point`（20 行，5 章 × 4 个知识点）与 `question_knowledge_point`（200 行）。
- 题库 5 章分属 3 个科目：Java（基础语法 / 集合 / 并发）、MySQL（索引）、Redis（缓存）——打标按 `subject + chapter` 双键关联，只按 chapter 会漏掉 80 题。
- 打标规则：`kp.sort_no = (q.id MOD 4) + 1`，确定性、可重跑（`INSERT IGNORE`）。

校验输出：

```
kp_total   link_total   untagged
20         200          0
```

每章 40 题均分到 4 个知识点，各 10 题。

## 2. 掌握度公式与单测

```
w_i     = 2 ^ ( -Δt_i / 14 )       Δt 单位为天（分钟折算）
mastery = Σ(w_i × correct_i) / Σ(w_i)
```

`MasteryCalculatorTest` 7 条用例全绿，其中手算基准：10 天前错 + 5 天前对 + 今天对 → 0.745（±0.001）。

样本数门槛 3，排序 `mastery 升序 → wrong 降序 → kpId 升序`（后两级保证并列时顺序稳定）。

## 3. 统计接口

`GET /api/stat/knowledge?subject=Java`（可选 subject）：

```
条数 20
Java 基础语法 数组与字符串        mastery=0.0 n=3 last=2026-12-04T22:15:06
MySQL 索引   索引失效场景          mastery=0.0 n=3 last=2026-12-04T22:15:09
Java 并发    线程池参数            mastery=0.0 n=3 last=2026-12-04T22:15:13
```

## 4. 双跑一致性（核心证据）

同一账号连续两次 `POST /api/report/generate`，间隔 65 秒避开限流：

| request_id | status | model | token_cost |
|---|---|---|---|
| f2a66915…6008 | 1 | deepseek-chat | 840 |
| ea982332…9cca | 1 | deepseek-chat | 817 |

`weakPoints` 两次完全相同：

```json
[{"name":"数组与字符串","mastery":0.0,"wrongRate":1.0,"wrongCount":3},
 {"name":"迭代器与并发修改","mastery":0.0,"wrongRate":1.0,"wrongCount":3},
 {"name":"索引失效场景","mastery":0.0,"wrongRate":1.0,"wrongCount":3},
 {"name":"缓存与库一致性","mastery":0.0,"wrongRate":1.0,"wrongCount":3},
 {"name":"线程池参数","mastery":0.0,"wrongRate":1.0,"wrongCount":3}]
```

`practiceQuestionIds` 两次也完全相同：`[81,82,121,122,170,171,166,167,163,169]`。

`causes` 两次不同（说明模型确实参与了生成，而不是缓存复用）：

- run1：「多个薄弱知识点在各自统计中均为全部答错…」「薄弱点分布在基础语法、集合、索引、缓存、并发等多个不同章节…」
- run2：「薄弱知识点集中在集合、索引、缓存、并发等进阶主题…」「整体正确率偏低但趋势平稳…」

## 5. 旧报告兼容

取 W5 期的 `requestId=b2842a29b9704d61b139063ede4894d2`（status=2，内容里没有 `mastery`）：

```
weakPoints[0] = {"name":"MySQL·索引","wrongCount":2,"wrongRate":1.0,"mastery":0.0}
keys = [overall, weakPoints, causes, suggestions, practiceQuestionIds, degraded]
```

读取接口自动按 `1 - wrongRate` 补 `mastery`，前端不用兼容两套结构。

## 6. 查询计划

```
id  table  type    key      rows  Extra
1   r      ALL     NULL     72    Using where
1   qk     ref     PRIMARY  1     Using index
1   kp     eq_ref  PRIMARY  1     Using index
```

`r` 走全表扫是因为表内只有 72 行，优化器判定比回表更便宜（`idx_user_time` 已在 possible_keys 里）；`question_knowledge_point` 用 `PRIMARY(question_id, kp_id)` 前缀命中并用覆盖索引，`knowledge_point` 走主键 `eq_ref`。同一结论在 `ai_report` 的索引实验里出现过（D-47）。

## 7. 复跑方式

```
mvn -o -pl project-a test          # 先跑测试（txlab 用专用账号，不碰 demo 数据）
py -3.9 scripts/seed_mastery.py    # 每知识点 3 条作答，幂等
docker stop study-app && mvn -o -pl project-a spring-boot:run
```
