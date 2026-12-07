# E1 演示链路（KP57）——终态 `NOT RUN`，逐要素分离

**结论**：E1 整体记 `NOT RUN`，原因是末环「模型自动选工具」在本代配置下不可达（非故障、非缺陷，是能力边界）。
链路的**前三环各自已在真容器上取到真 HTTP 证据**，第四环只有单测层证明。禁把「三环通过」写成「E1 通过」。

## 1. 四环与判定

| 环 | 内容 | 本代取证层 | 判定 | 证据 |
|---|---|---|---|---|
| R1 | 用户提问进 `/api/v1/ai/chat` | 真 HTTP | `PASS`（端点通、参数校验生效） | `e2e-http-transcript.jsonl` tag `E4-chat-blank`（空白提问 → `4001`） |
| R2 | 检索命中 | 真 HTTP | `PASS` | tag `E3-search-empty`（`/api/v1/retrieval/search` → 200，空集合法） |
| R3 | T1/T2/T6 在审计序列内出现 | 单测层 | `NOT RUN`（端到端层未复现） | 前代 `ToolAuditSamplesTest`/`D54FaultInjectionTest` 结论沿用 |
| R4 | 响应含草稿标识且真库回读 `draft_status='PENDING_APPROVAL'` | 真库回读 | `NOT RUN` | 草稿行存在但由夹具写入，非模型链产物（见 §3） |

## 2. 末环不可达的机制（不是猜测，是代码位）

`MockAiChatService#chatWithTools` 在 L191-198 显式**不选择任何工具**——mock 模式下模型面是确定性桩，
工具编排不会由"模型"发起。要让 R3/R4 在端到端层成立，必须 `app.ai.mode=deepseek` 打真模型，
而真模型调用属 **A-35 未获显式授权**（会产生费用且响应不确定）。

因此本代 E1 的正确表述是：**末环受模型授权阻塞，前三环已达端到端层级**。

## 3. 真库回读的实际状态（与 E1 期望不同，须分开陈述）

`one_ticket_draft` 在本轮取证后的真库状态：

| draft_id | draft_status | 来源 |
|---|---|---|
| `D54E2EDRAFT0001` | `APPROVED` | 夹具建行 + tag `E2-admin-ok` 管理员批准 |
| `D54E2EDRAFT0002` | `REJECTED` | 夹具建行 + tag `H54-spoof-admin` 管理员驳回 |
| `D54E2EDRAFT0003` | `APPROVED` | 夹具建行 + tag `E5-approve-1st` |

三行均由**夹具 DML** 建为 `PENDING_APPROVAL`，再由 HTTP 裁决流转，**不是模型链产物**。
H54 的「链路终点必停 `PENDING_APPROVAL`」因此只能由两条替代证据支撑：

1. 工具面无批准入口——`ToolNames` 六常量与 6 份 schema 的 `enum` 允许值扫 `APPROVE|APPROVED|REJECT` 命中 **0**
   （schema 全文命中 2 处，均在 T4 的 `description` 评审叙事里，`D54EndToEndApprovalTest#modelHasNoApprovalEntryPoint` 分位锁定）；
2. 批准唯一入口是 `POST /api/v1/ticket/drafts/{draftId}/approve` 且带 `requireAdmin`（端点面登记见 `api-tool-catalog.md` §2）。

## 4. 若要真正跑通 E1 需要做什么（交用户决定）

- 授权 A-35（真模型），并以 `AI_MODE=deepseek` + `DASHSCOPE_API_KEY` 重启容器，重复本件 §1 的 R3/R4 取证；
- 或在演示包里显式声明"末环为人工触发"，把 E1 降级为「半自动链路演示」，报告口径同步改。

两条路都超出本轮相关性闸门，本代不擅自执行。
