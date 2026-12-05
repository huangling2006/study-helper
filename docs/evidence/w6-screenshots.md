# W6 截图证据索引（2026-12-05）

图片在 `docs/evidence/screenshots/`，按演示与验收顺序编号。都是当天在容器版 `study-app` 上实拍，不是拼图或文字渲染。

| 文件 | 拍的是什么 | 关键信息 |
|---|---|---|
| `01-四容器与镜像.png` | `docker ps --filter name=study` + `docker images \| grep study-helper` | 四容器 healthy；镜像 `study-helper/app:v1.0`，IMAGE ID `a13384879a5a`，684MB / 磁盘 224MB |
| `02-doc-html六分组.png` | knife4j `http://localhost:8080/doc.html` 首页 | 六个分组：用户模块、错题本模块、AI学情报告、答题模块、统计模块、题库模块（当天补 `@Tag` 后统一为中文名）；21 个接口，GET 13 / POST 6 / PUT 1 / DELETE 1 |
| `03-SSE五段.png` | `py -3.9 scripts/check_sse.py` | `['status','segment'×5,'done']`，段顺序 `overall/weakPoints/causes/suggestions/practiceQuestionIds` |
| `04-DLQ队列与审计消息.png` | `rabbitmqctl list_queues` + management API 读 DLQ 首条 | retry 0 / main 0 / dlq 1；payload `requestId=0a82e6f9…`、`userId=52`、`detail=w6 injected update failure`，即组 6 S2 的审计消息；读取用 `ack_requeue_true`，不消费 |
| `05-benchmark组1.png` | `sed -n '99,118p' docs/benchmark.md` | 容器基线组 1：q-list P95 64.2ms、wrong-hot 51.2ms、stat/today 69.4ms，fail 全 0 |
| `06-报告对照-AI与降级.png` | `ai_report` 两条记录并排 | `status=1 / cost=844 / model=deepseek-chat` 与 `status=2 / cost=0 / model=template-v1 / error_msg=401` |

两处与最初清单的差异：

1. 原计划「四容器」和「镜像行」两张，实际同屏可读，合并为第 1 张。
2. 第 6 张改为报告对照（AI 真跑 vs 模板降级）。原来的「镜像行」已被第 1 张覆盖，空出来的位置放这条更能说明降级链路。

复现：容器版 app 在跑，分别执行 `docker ps/images`、打开 `/doc.html`、`scripts/check_sse.py`、`rabbitmqctl list_queues`、`sed` 打印 benchmark 段、以及查 `ai_report` 的 SQL。
