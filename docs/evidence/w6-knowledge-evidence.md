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


## 8. 2026-12-05 复跑（批次 3 收尾）

环境：本地 JVM（JDK 21，`mvn -o -pl project-a spring-boot:run`，未设 -Xmx，默认堆），MySQL 8 / Redis 7 / RabbitMQ 3.13 在容器（限额 768 / 256 / 512 MB），Windows 11。账号用库里现存的 demo（`user_id=1`），早期文档里的 wrongtest1 已在 2026-11-18 空库重建时消失。

### 8.1 验收项（20/20）

原 18 项中的 17 项由脚本一次跑完，第 16 项（AI 失败降级）单独跑（要临时把 key 换成坏的），另加 3 个本批次新增检查。逐项实测见 `w6-rerun-raw.txt`，要点：

| 范围 | 实测 |
|---|---|
| 历史列表分页 | size=10 / size=20 均 total=5（与 `ai_report` 行数一致）；size=21 → 400 `size:最大不能超过20` |
| 参数上限 / 鉴权 | trend days=100 → 400；无 token → 401 |
| 科目分布对账 | Java 40 / MySQL 16 / Redis 16，合计 72 = 近 30 天 `user_answer_record` 行数 |
| 重练埋点 | 错题 qid=81 故意答错：Redis `stat:answer:1:20261205` t 0→1，`/stat/today` 同步 0→1，打卡位 bit4=1，MySQL/Redis diff=0 |
| 报告生成 | `POST /api/report/generate` → 200 status=0，60 秒内连点 → 429；落定 **status=1、tokenCost=844、content 926 字符** |
| SSE | `['status', 'segment' ×5, 'done']`，段顺序正确 |
| 越权/不存在 | 404 |
| 题目按知识点筛 | `knowledgePointId=41` → total=10（`/api/question/list`） |
| 知识点接口 | `subject=Java` → 12 条，mastery 升序 |

AI 失败降级（第 16 项，独立实例 + 无效 key）：新账号 degtest2 答 3 题（1 对 2 错）后生成报告，落定 **status=2、tokenCost=0、degraded=true**，模板文案为「近 30 天答题 3 道，正确 1 道，正确率 33.33%，趋势平稳」，causes/suggestions 非空，`model=template-v1`。weakPoints 为空是因为该账号每个知识点样本 <3，与 `min-samples` 口径一致。

### 8.2 压测组 1（本地 JVM，c=100，30 秒，单机客户端）

| 接口 | n | avg | p50 | p95 | p99 | QPS | fail |
|---|---|---|---|---|---|---|---|
| `/api/stat/subject`（SQL 聚合，无 kp join） | 52353 | 57.1 ms | 54.8 | 101.2 | 166.5 | 1742 | 0 |
| `/api/stat/today`（Redis HASH 读） | 35714 | 82.6 ms | 82.0 | 123.4 | 235.2 | 1188 | 0 |
| `/api/stat/knowledge?subject=Java`（三表 join + Java 侧衰减） | 30357 | 97.6 ms | 89.8 | 208.7 | 297.2 | 1009 | 0 |

原始行见 `w6-bench-group1.jsonl`。知识点接口比 subject 高 107.5 ms p95：差别不在同一条 SQL 变慢，而是它多拉 72 行明细回 Java 做按时间衰减，subject 是在库里聚合完只返回 3 行。三组数字与容器基线（stat/today p95 69.4 ms）不可直接比较，JVM 与资源限额都不同；同一台机上的组间相对关系才有意义。

### 8.3 组 6 MQ 五场景（容器内 app，`study-helper/app:v1.0`；本次跑的是 11-20 构建的镜像 `3efd6a1e4698`，MQ 相关代码此后未改，当天晚些时候镜像已按新代码重建为 `a13384879a5a`）

| 场景 | 实测 |
|---|---|
| S1 停 broker 后生成 | 接口 200，落库 **status=2 / tokenCost=0 / model=template-v1 / error_msg=publish_failed**，无 status=0 僵尸行 |
| S2 消费异常重试 | 触发器注入前 4 次 UPDATE 失败，最终 **status=2 / retry_exhausted**，DLQ 收到 1 条审计消息（payload requestId=0a82e6f9…，detail=w6 injected update failure） |
| S3 消费中 kill | kill 后重启，最终 **status=1**，该 requestId **只有 1 行** |
| S4 重复投递 | status/tokenCost `1/844 → 1/844`，幂等拦截日志 +1 |
| S5 队列深度 | 停消费者后投 300 条，队列 285（逐条走 management API，投递耗时 102 秒），恢复消费者后 **4 秒清空，约 71 条/秒** |

脚本原始输出见 `w6-mq-rerun-raw.txt`。

### 8.4 采样口径与已知不一致

1. S2 的 `DLQ 0 → 0` 是采样问题：脚本在状态刚变成 2 时立即读队列，RabbitMQ management 的统计有约 5 秒延迟。事后用 `/api/queues/%2F/study.report.dlq/get` 取到 1 条未消费消息，requestId 与本次一致。S3 的 `messages=0 unacked=0` 同理，是 kill 后 broker 尚未判定连接断开的时序，最终结果以「status=1 且行数=1」为准。
2. `GET /api/stat/knowledge` 在 mastery 并列时原先按**知识点名称**排序（`StatService` 用 `thenComparing(getName)`），而报告里的 Top5 按 **wrong 降序 → kpId 升序**（`ReportAggregator.sortWeak`）。实测 kp 44/48/60 三个 mastery 都是 0.0：修复前接口返回 44、60、48，报告给的是 44、48、60。2026-12-05 已统一：`StatService.sortForWeakest` 改为 mastery 升序 → wrong 降序 → kpId 升序，响应补 `kpId`、`wrong` 两个字段；改后实测接口返回 44、48、60，与报告一致，`StatServiceWeakSortTest` 两条用例锁住顺序（含「mastery 不同时以 mastery 为主键」）。

未覆盖：组 2—5 本次未重跑；三个新接口没有前端页面；tag v1.0 已在本轮收尾时打并推送双远端。
