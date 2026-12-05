# KP35 端点台账增量（D52 功能轮）

- 统计口径：扫描 `src/main/java` 下全部 `.java`，按方法级 `@(Get|Post|Put|Delete|Patch)Mapping` 注解逐条计数（大小写敏感），类级 `@RequestMapping` 前缀拼为完整路径。
- 前代基线在册值：**57**（见 `logs\D52\scan-verify-R01.log` S-05 段）
- 本轮实测总值：**59**
- 增量：**+2**（本代唯一新增控制器 `TicketApprovalController`）
- 守卫同步：`Z5InjectionDefenseTest` 端点基线断言已由 57 改为 59

| # | 方法 | 完整路径 | 鉴权 | 说明 |
|---|---|---|---|---|
| 1 | POST | `/api/v1/ticket/drafts/{draftId}/approve` | requireAdmin + fail-closed | 人工裁决入口，零请求体 |
| 2 | POST | `/api/v1/ticket/drafts/{draftId}/reject` | requireAdmin + fail-closed | 人工裁决入口，零请求体 |

## 偏差登记

- 任务书 §8.3 书写的路径是 `/api/ticket/...`，实交为 `/api/v1/ticket/drafts/...`：本仓 20 个控制器全部挂 `/api/v1` 前缀，补前缀属对齐既有惯例，登记为偏差而非静默改。
- 本代端点全部为 `POST`：裁决是写操作，禁可被 GET 预取触发（`D52ApprovalApiTest` AP-16 锁 405）。