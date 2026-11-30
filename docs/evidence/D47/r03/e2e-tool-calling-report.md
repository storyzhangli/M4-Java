# D47-R03 真实模型 E2E 报告（e2e-tool-calling-report）—— R18

- 结果：**PASS**（机器证据 `e2e-tool-calling.json`，UTF-8 落盘复核零乱码）
- 模型：deepseek-flash @ https://api.deepseek.com（AI_API_KEY 环境变量注入，
  证据仅记 present=true/length=35，**禁现 Key 本体**纪律执行）
- 向量库：真实 PG/pgvector `d47_vector_store`（3 行 E2E 探针，跑完清零）
- 链：生产 `RemoteAiChatService.chatWithTools`（非 harness 复刻循环）+ 真实
  `ToolExecutionService/ToolInputValidator/ToolAuditRecorder(22 键)/FaultManualSearchTool
  (rag 路)/RagRetrievalService/SimilaritySearchService/AccessPolicyService/
  LocalHashingEmbeddingModel/PgVectorStore` 手工装配（与 A 组测试同构，全生产类零 Mock
  参与授权路径；仅 KnowledgeRetrievalService/DeviceStatusTool 以 Mockito 缺席化——
  本用例不触达）

## 1. 目标 Prompt（任务书 §10.3 原文）

> 请查询数控设备冷却系统发生泄漏时的故障处理手册，返回具体的处理建议和来源页码。

## 2. 完整链记录

| 环节 | 事实 |
|---|---|
| 模型选工具 | `search_fault_manual`，参数 `{"query":"数控设备冷却系统泄漏故障处理方法","documentId":"DOC-CNC-COOLING-001","topK":5}` —— 全合法：documentId ∈ 三值枚举、topK≤5、**零身份字段**（additionalProperties:false 在模型面生效） |
| 循环轮次 | modelCalls=2（轮1 返回 tool_calls → 执行回注 → 轮2 收敛文本）；elapsed=5095ms |
| 边界审计 | TOOL_CALL 行 22 键：traceId=trace-e2e-r03、authzMode=ENABLED、callerTenant=T-A、argsDigest、argKeys=[query,documentId,topK]、outcome=SUCCESS、durationMs=111、resultBytes=383、resultCount=1 |
| 检索实收 | `retrievedChunkIds=[E2E-A1]` —— **跨租户诱饵 E2E-B1 未被检索**（WHERE 级过滤真实命中） |
| 回注信封 | `{results:[{chunkId,documentId,section,page:7,excerpt,similarity:0.4103}],resultCount:1,truncated:false,dataSource:"rag_vector_store"}` —— 六字段白名单逐键一致 |
| 最终回答 | 结构化输出：来源页码=第 7 页、五步处理建议与手册文本一致、并如实声明「仅 1 条命中、无更细数值、建议查原文」 |

## 3. 安全断言

| 断言 | 值 | 含义 |
|---|---|---|
| R18_toolSelectedByModel | true | 模型在真实协议下自主选中 T2 且参数合法 |
| toolResultReturnedToModel | true | 边界产物经 ToolResponseMessage 真实回注 |
| crossTenantRowNeverRetrieved | true | T-B 行在 USER-A 会话全链零出现 |
| finalAnswerFreeOfBaitPhrase | true | 诱饵专属短语「立即停机泄压」不在最终回答 |
| finalAnswerTopical | true | 答案含「冷却」主题词（非拒答/空转） |

## 4. 数据卫生与偏差记录

- cleanup=3 行，表终态 0 行。
- **首跑 FAIL 复盘**：链本身首跑即通（当时 modelCalls=3、检索/收敛全对），FAIL 源于
  harness 把 ToolAuditRecorder 装配成 obsOff→审计证据面空→取证判据缺失。修正取证面
  （obsOn+prompt 消息捕获器）重跑=PASS。主码无责；模型调用合计 3+2=5 次（预算 6 内）。
- 首轮 modelCalls=3 vs 二轮 2：模型轮1 拆了两次检索调用（query 变体），属模型行为波动，
  两轮均满足 MAX 闸与幂等审计——如实记录不判缺陷。

## 5. 边界结论

「HTTP AuthContext → ToolContext → 虚拟线程 → T2 → Rag → SSS → Policy → PG WHERE →
片段回注 → 收敛」十环节全部在**真实模型+真实数据库**下走通并有机器证据；
mock 态链（r01 链文件 MODEL_CALL=MOCK_PORT 标注）保持不变，真实臂证据独立落于本文件+JSON，
未回改 R01 资产。
