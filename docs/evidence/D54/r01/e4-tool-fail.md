# E4 工具失败端到端复现（KP60）——`NOT RUN`，机制性不可达（非故障）

**结论**：本代**无法**在真 HTTP 层复现"工具失败"场景。原因不是环境没连上，而是这条链在 HTTP 面上没有入口。
按 §5.2「须先真连/真起一次，禁未试即判」的纪律，本件先陈述已做的尝试与实测，再记 `NOT RUN`。

## 1. 已实测的三项前置（决定 NOT RUN 的成因）

| 探测项 | 方法 | 实测结果 |
|---|---|---|
| 是否存在"直调工具"的 HTTP 端点 | 扫 `*Controller.java` 内 `Mapping("...tool/invoke/execute...")` | **零命中**——59 条端点里没有工具执行入口 |
| mock 态下模型是否选工具 | 读 `MockAiChatService#chatWithTools` L191-198 | 显式不选工具（确定性桩），故 `POST /api/v1/ai/chat` 不会触发工具序列 |
| 是否存在配置化故障注入开关 | 扫 `fault.inject` / `injectFault` / `FAULT_INJECT` 字面量 | **零命中**——D53 的五类注入是测试代码内注入（ListAppender / 反射改桩），不在运行配置面 |

三条合起来：**工具面在 HTTP 上是不可直达的**，要端到端复现工具失败必须打真模型（A-35）。

## 2. 本代在 HTTP 层实际取到的失败族（可陈述的部分）

| tag | 请求 | HTTP | `code` | 语义归属 |
|---|---|---|---|---|
| `E4-draft-absent` | `POST /api/v1/ticket/drafts/D54NOPE00000001/approve` | 200 | 4040 | 数据缺失 → `TICKET_DRAFT_NOT_FOUND`，且审计仍写 1 行（`DENIED/DRAFT_NOT_FOUND`） |
| `E4-doc-absent` | `GET /api/v1/documents/D54-NO-SUCH-DOC` | 200 | 4001 | 资源不存在被折进 `PARAM_INVALID`——观察项，见 §3 |
| `E4-chat-blank` | `POST /api/v1/ai/chat`，`message` 空白 | 200 | 4001 | 参数校验在模型调用之前生效，符合 L16 语义 |
| `E4-blank-id` | `POST /api/v1/ticket/drafts//approve` | 200 | 5000 | 空路径段 → 无映射 → 兜底 5000，属误折叠，见 §3 |

## 3. 两处码族观察项（登记偏差，不擅自改码）

1. **4001 承载"资源不存在"**：`GET /api/v1/documents/{absent}` 回 `PARAM_INVALID` 而非 404 族。
   同一语义在草稿面用的是 4040，两张面的码族不一致，属可观测性缺陷而非功能错误。
2. **5000 承载"路由不存在"**：`NoResourceFoundException` 被 `GlobalExceptionHandler` 当未预期异常兜底。
   对使用者的影响是把 404 类问题伪装成服务端故障。

两条都只登记，不在本代改（`ResultCode` 集合与端点面属 H59/§8.4 冻结面）。

## 4. 若要闭合 E4

- 授权 A-35 后：以 `AI_MODE=deepseek` 起容器，用一条必然触发工具且数据源不可达的提问（例如让 T5 走空库窗口），
  比对 HTTP 响应 `code`、审计日志 `errorCode` 与 D53 单测层结论三者是否一致；
- 或（成本更低）新增一个仅限测试 profile 的工具直调端点——但那是**新增端点**，
  直接违反 §6 相关性预裁（端点基线 59 不变）与 H59，须你先裁决是否解禁。
