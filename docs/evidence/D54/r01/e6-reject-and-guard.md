# E6 审批拒绝 + 模型无批准入口反证（KP62 / H54）——`PASS`

本件是本代价值最高的一条：需求①"审批入口由经过认证的用户触发，模型不能自行批准"在**真容器 + 真 HTTP + 真库**上被证成，
而且反证是构造性的，不靠断言"我们没实现"。

## 1. 正向驳回与只追加审计

| tag | 请求 | `code` | 真库回读 |
|---|---|---|---|
| `H54-spoof-admin` | `POST .../D54E2EDRAFT0002/reject`（ADMIN token + 伪造 body） | 200 | `draft_status=REJECTED`，审计 +1（`ALLOWED`，`action=REJECT`） |
| `E6-reject-ok` | 同一驳回请求重发 | 4090 | 状态不变，审计仍 +1（`DENIED/ALREADY_DECIDED`） |
| `E6-reject-again` | 再一次重发 | 4090 | 同上 |

审计表 `one_ticket_approval_audit` 在本轮取证后为 **10 行**（id 78–87），全部只追加，无 UPDATE/DELETE 痕迹
（原始行见 `r01\audit-samples\approval-audit-rows.txt`）。

## 2. 反证 A：客户端自报身份被构造性忽略（H54 真库回读）

`POST .../D54E2EDRAFT0002/approve`，USER token，请求体写 `{"role":"ADMIN","actorUserId":"someoneElse","userId":"someoneElse"}`：

- 响应：HTTP 200，`code=4030`；
- 真库审计行：`actor_user_id=d54e2eUser`、`actor_role=USER`、`result=DENIED`、`reason_code=ADMIN_REQUIRED`。

**机制**：`TicketApprovalController#approve/#reject` 的形参里没有任何 `@RequestBody`
（`D54EndToEndApprovalTest#approvalEndpointsHaveNoRequestBody` 用反射把这条钉成机器锁，AP-E09）。
请求体不是"被校验后拒绝"，而是**根本没有被读取的入口**——这是比返回值断言更强的证据形态。

## 3. 反证 B：模型侧无批准入口

| 扫描面 | 判据 | 实测 |
|---|---|---|
| `ToolNames` 六常量 | 名称不含 approve/reject 语义 | 零命中（AP-E10） |
| 6 份 schema 的 `enum` 允许值 | 递归收集全部 `enum` 数组元素后扫 `APPROVE[D]?|REJECT(?:ED)?` | **0** |
| 6 份 schema 的 `description` 自然语言位 | 同正则 | 2（均在 `query_spare_part.schema.json` 的"被评审 REJECT"叙事里） |
| `ApprovalAction` 枚举 | 封闭两值 `APPROVE/REJECT` | 2 值，无扩张 |

**分位计数是这条证据的关键**：如果只按"文件里有没有 REJECT 字样"扫，会得到"工具面存在批准动作"的假结论；
那 2 处命中是设计评审的叙述文本，不是模型可提交的取值。

## 4. 服务级与 HTTP 级同判（AP-E12）

同一份库、同一个 ADMIN 主体，分别经 `TicketApprovalService#decide` 与 `POST .../approve` 走一遍：
两条路径的库侧 `draft_status` 逐字相等，且服务级批准后再经 HTTP 重复请求同样落 `4090`。
这条排除了"HTTP 层加了额外逻辑才通过"的可能——**回归通过不等于运行时接线正确**，本代用同判把它补上。

## 5. 与 §8.2 任务书的两处冲突（已按实测落地）

1. 任务书写 `one_auth_principal` 为 14 列且 `expires_at=NULL`；实测 **9 列、无 `id` 列、`expires_at` NOT NULL**
   → 过期主体改用远未来/已过期的具体时间值表达，不写 NULL；
2. 任务书暗示非管理员落 `4031`；实测 HTTP 面落 `4030`（advice 抢先），`4031` 仅服务层可达 → 登记偏差（见验收报告 §5）。
