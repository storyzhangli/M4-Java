# E3 空检索 vs 检索失败分列（KP59 / H57）——`PASS`（并暴露一条路由存在性缺陷）

**结论**：空集与失败在真容器上确实走两条不同路径——空集落成功码 200，参数错误落 4001，
"路由根本不存在"则落 5000。三者不混，H57 成立。
但本代实测发现：`5000` 里混进了一类**不该算系统故障**的形态（未注册路由），已登记偏差。

## 1. 三条独立取证（原始行见 `e2e-http-transcript.jsonl`）

| tag | 请求 | HTTP | `code` | 语义 |
|---|---|---|---|---|
| `E3-search-empty` | `POST /api/v1/retrieval/search`，查询词 `ZZZ绝不可能命中的词QQTMP9`，`topK=5`、`threshold=0.0` | 200 | 200 | **空集**：命中 0 条仍是成功响应 |
| `E3-search-blank` | 同端点，`query` 为空白 | 200 | 4001 | **参数错误**：`PARAM_INVALID`，不进检索 |
| `E3-hybrid-empty` | `POST /api/v1/hybrid/retrieval/search` | 200 | 5000 | **该路由不存在**（见 §2） |
| `E3-list-documents` | `GET /api/v1/documents` | 200 | 200 | 文档面有数据（`DOC-CNC-COOLING-001` 等），排除"整库为空"这一混淆解释 |

第四行是必要的对照：如果只给空集证据，无法区分"检索命中为空"与"数据源整体为空"。

## 2. `E3-hybrid-empty` 的真实原因（原判定被推翻一次）

首轮我把这条 5000 读成"混合检索故障"。复查明细：

- `HybridSearchController.java:24` 挂 `@ConditionalOnProperty(prefix = "app.hybrid", name = "enabled", havingValue = "true")`，
  而 `application.yml:358` 的 `enabled: ${HYBRID_ENABLED:false}` 缺省关（L352 注释自述"无 `matchIfMissing`，关闭时零行为差异"）；
- 因此该 Bean 根本没装配，请求落到静态资源处理器 → `NoResourceFoundException`；
- 兜底 `GlobalExceptionHandler` 把它折成 **5000**，而它语义上属 404 族。

同一兜底路径还吞掉了另一条：`POST /api/v1/ticket/drafts//approve`（空 `draftId`，tag `E4-blank-id`）同样回 5000。

**后果**：运维看到 5000 会以为是系统故障，实际是"路径不存在"或"开关未开导致的路由缺席"。
这与本代主命题（开关矩阵决定可达性）直接相关，已作为 KP63 的反证之一与 H57 的边界补强登记（见验收报告 §5）。

## 3. 审计面 `outcome` 字段是否也分列（KP59 的后半句）

任务书要求"二者在审计记录 `outcome` 字段上取值不同"。实测分两栏陈述，不合并：

- 工具执行侧的终态由 `ToolOutcome` 表达，七值封闭（`SUCCESS/EMPTY/DENIED/TIMEOUT/INVALID_ARGS/BACKEND_FAIL/DISABLED`，
  反射实测 7 值，见 `D54CatalogGuardTest#toolOutcomeStaysSevenValues`）——空集与后端失败在其中是**两个不同值**，符合分列要求；
- **审批审计表** `one_ticket_approval_audit` 不含 `outcome` 列，其字段面是
  `result(ALLOWED/DENIED) / reason_code / from_status / to_status / actor_*`（实测 14 列），
  因此"检索 outcome"不会落到这张表里。任务书这一句的表面对象应是工具审计日志面，非审批审计表。

该差异属**证据形态表述问题**而非功能缺陷，登记在验收报告 §5，禁以"字段不同名"直接判 FAIL。

## 4. 未验证项

- `rag_vector_store` 态下的检索证据未取（本代容器以 `D54_TOOL_KB_SOURCE=corpus` 起，
  启动日志的 WARN 已明示走的是离线辅助链）。PG 面本代实测可达（`PostgreSQL 18.7`、`vector 0.8.7`、
  `d54_vector_store` 存在且 0 行），但"表存在且为空"不等于"RAG 验收通过"——该场景记 `NOT RUN（开关未切）`。
