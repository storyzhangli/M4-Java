# D47-R03 设计裁决（design-decisions）—— 任务书 §13.2 七题

## 1. AuthContext 如何显式传播

`HTTP 过滤器解析 → request attribute → ChatController 装配 ToolTurnRequest 时经
ToolExecutionService.controlledContext(auth, scope, traceId, deadline, sessionId, message)`
写入受控键 `TOOL_CTX_AUTH_CONTEXT`（常量键+受控类型白名单，禁业务集合裸入）→
边界在**虚拟线程提交前**从 Map 取值 → `FaultManualSearchTool.viaRag` 取键调用
`retrieve(query, auth)` → `search(request, auth)` → `andWithAccess(business, auth)`。
身份以**方法参数**跨越线程边界，不以任何 ThreadLocal 形态跨线程。

## 2. 为什么不能依赖 RequestContextHolder

`RequestContextHolder` 基于 inheritable ThreadLocal；JEP 444 下虚拟线程执行器
（`newVirtualThreadPerTaskExecutor`）**不继承**父线程 inheritable 值——工具在虚拟线程内
执行时 Holder 为空。若退化为 ThreadLocal 全局复制传播，则引入「线程复用串号」与
「身份来源不可审计」两类更难排查的缺陷。显式参数传递使身份成为**调用链数据**，
可被 A1 类污染夹具证伪（Holder 被伪造为 TENANT-B 时谓词仍=T-A）。

## 3. 如何保证权限过滤发生在 Top-K 前

不新增自研 SQL，复用 `PgVectorStore` 的 `SearchRequest.filterExpression` →
metadata SQL WHERE 下推路径。证据策略分两层：
①单元层（M 组）：fake VectorStore 捕获实收 request 的谓词对象（三键 AND、身份值、
与业务谓词共存）——证明**下发面**装配正确；
②数据层（IT）：构造「不可见行全局相似度第一」的数据序，topK=1 过滤检索仍返回可见行。
若过滤在 Java 后处理，窗口=[不可见行] 删除后必 EMPTY。**非空 ⇔ WHERE 在 LIMIT 前**。

## 4. 如何复用现有 RAG 检索链

T2 不复制任何 embedding/检索/重排逻辑：`viaRag` 委托既有
`RagRetrievalService→SimilaritySearchService→VectorStore` 链，仅**新增显式身份重载**
（旧单参重载原样保留给 HTTP 同步链，A5 锁行为恒等）。rerank 缺席口径沿袭 D46 裁决
（工具路 topK≤5 无需精排）。零新增依赖、零 pom 变更。

## 5. 如何防止 FunctionToolCallback 绕过执行边界

结构三重锁：①`internalToolExecutionEnabled(false)` 硬编码于适配层（框架永不自动执行）；
②应用侧循环显式 `executionService.execute`（校验/剥离/deadline/审计全链）；
③main 码无 `ToolCallbackProvider` Bean（autoconfigure 无聚合对象）。
`ToolCallbackBoundaryGuardTest` 将 ①②的可回退点固化为测试；D48 接线前禁建 Provider
条款沿用 R02。

## 6. 如何处理缺失身份和权限服务

- 身份缺失（ctx 无 auth 键/null 入参）：显式重载**抛 CONTEXT_MISSING**（AccessDeniedException
  族）→ 工具层 DENIED 4030，向量面零调用（A2 真实实例断言，禁 mock 自证）。
- 权限服务缺失（provider.getIfAvailable()=null 且 enabled）：POLICY_BROKEN 上抛 →
  DENIED 4030（contextFailure=true），**绝不折叠为 BACKEND_FAIL/EMPTY**（A3 锁）——
  fail-closed 双向：既不放行，也不伪装成数据故障。

## 7. 如何保证旧 RAG 调用链兼容

旧 `retrieve(query)`/`search(request)` 签名、异常路径、谓词生成全部保留（仅内部
doSearch 重构共享）；A5 用例锁 disabled 态行为恒等：无身份 ctx 走旧重载、
无谓词下发（C05 零差异纪律）、EMPTY 语义不变。既有 172 测试零迁移零禁用零弱化
（194 全绿=172+22 新增）。
