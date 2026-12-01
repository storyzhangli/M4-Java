# D48 端点与 ADMIN 面清单（D8 双口径，本轮 2026-12-01 实扫）

> 扫描根：`D48\D48_WOQADT\src\main\java`；判据 A=`@(Get|Post|Put|Patch|Delete)Mapping` 注解行；
> 判据 B=方法体 `policy.requireAdmin(...)` 调用点（D8：注解行 ADMIN 命中=**0**，禁用注解口径）。

## 1. 口径 A：端点总数 = 57（本轮实测）

| 文件 | Mapping 行数 |
|---|---|
| document\controller\DocumentController | 8 |
| document\vectorindex\VectorIndexController | 7 |
| prompt\PromptTemplateController | 7 |
| one\web\OneVectorIndexController | 5 |
| document\table\TableController | 4 |
| controller\ChatController | 2 |
| document\embedding\controller\EmbeddingController | 3 |
| document\sync\DxxSyncController | 3 |
| document\vectorstore\PgVectorController | 3 |
| history\HistoryController | 2 |
| hybrid\web\HybridKeywordIndexController | 2 |
| one\web\OneEmbeddingController | 3 |
| controller\ChatStreamController | 1 |
| device\DeviceChatController | 1 |
| document\retrieval\SimilaritySearchController | 1 |
| hybrid\web\HybridRagController / HybridSearchController | 各 1 |
| one\web\OneRagController / OneSimilaritySearchController | 各 1 |
| rag\controller\RagController | 1 |
| **合计（20 文件）** | **57** |

任务书 §0.2 基线 57 复验一致；D48 新增工具面为 ToolCallback（非 HTTP 端点），零增减。

## 2. 口径 B：requireAdmin 调用点（实测 8 文件 13 行）

| 文件 | 行 | 形态 |
|---|---|---|
| access\AccessPolicyService | L113 | 定义 `public void requireAdmin(AuthContext)` |
| document\controller\DocumentController | L95 | `policy.requireAdmin(context)` |
| document\sync\DxxSyncController | L72 | 同上 |
| document\table\TableController | L79 | 同上 |
| document\vectorindex\VectorIndexController | L77 | 同上 |
| document\vectorstore\PgVectorController | L41/L44 + L53/L62/L71 | 私有包装 `requireAdmin()`（内调 policy L44）+ 3 处包装调用 |
| hybrid\web\HybridKeywordIndexController | L49 | `policy.requireAdmin(policy.requireCurrent())` |
| one\web\OneVectorIndexController | L65 | `policy.requireAdmin(context)` |
| prompt\PromptTemplateController | L57 | 同上 |

**policy.requireAdmin 调用点=8 处（8 文件，含 PgVectorController 私有包装体内 L44 一处；包装定义 L41）；端点实际受 ADMIN 策略门数=7 直接调用端点 + 3 经包装端点（L53/L62/L71）=10 处。**（R02 勘误：本行 R01 原文「直接调用点 9 处（7 文件）+1=10」为算术失准——8 文件各仅 1 处调用，直接端点=7。）

## 3. 偏差登记（禁历史数字断言，H8）

- 任务书 D8 清单列 5 文件（Document95/Sync72/Table79/VectorIndex77/PgV41→44）；本轮实测另有 **HybridKeywordIndex49、OneVectorIndex65、PromptTemplate57 三个直接调用点未列入** → 任务书清单不全，登记口径漂移；本文以实测为准。
- 历史 ADMIN 数字（如「22」）禁止作 D48 断言（任务书 D8 明令 + D47 前例「22 ADMIN 失准」）。
- Z5 C13 快照锚以本轮实测分布为准（ADMIN 分布文件数=8）。
