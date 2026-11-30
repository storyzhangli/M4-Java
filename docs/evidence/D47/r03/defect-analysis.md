# D47-R03 缺陷分析（defect-analysis）

基线 `891d530`（R02）。以下六项 + 两项登记，全部以实扫代码为准；扫描全文见
`docs/temp_docs/D47/D47-R03-扫描结论与整改方案.md`（任务书五项全属实，另新增发现两项）。

## R03-01（P0）T1 跨用户会话历史读取 —— 已修复 @ `1e27ddb`

- **文件**：`com/zl/d47/tool/DeviceStatusTool.java` rebuildProjection（原 L117-127）
- **根因**：从 ToolContext 取 sessionId 后直接 `historyService.getContextWindow(sessionId)`，
  无任何归属校验。`ChatHistoryService.requireOwnedSession(owner, sid)`（L287-298，
  不存在/非归属统一抛「会话不存在或无权访问」，不泄漏存在性）**已存在但工具层未复用**。
- **影响**：模型诱导 T1 携带他人 sessionId 即可把他人会话内容带入 prompt——跨用户数据泄露，无防线条。
- **修复**：enabled 态读取前 `requireOwnedSession(auth.userId(), sessionId)`，
  拒绝映射 DENIED 4030；disabled 态保持 H1 零差异（见 R03-01b）。
- **验证**：`DeviceStatusSessionOwnershipTest` X1-X4（核心锁：非归属/不存在会话时
  `verify(historyService, never()).getContextWindow(any())` —— **读取动作本身被阻断**，
  非读到后丢弃；X3 锁两者错误消息逐字一致）。

## R03-01b（登记，不修）disabled 态无可校验归属

- auth=null 合法（ACCESS_ENABLED=false 世界线），归属校验无从谈起。保持 H1 零差异语义，
  注释登记；任务书 X 组前提本身限定 ACCESS_ENABLED=true。

## R03-02（P0）虚拟线程身份丢失 —— 已修复 @ `7c2197e`

- **文件**：`rag/retrieval/RagRetrievalService.java`（原 L51-53）、
  `document/retrieval/SimilaritySearchService.java`（原 L98-101）
- **根因**：两处经 `policy.requireCurrent()` → AuthContextHolder → `RequestContextHolder`
  （inheritable ThreadLocal）。而工具执行在
  `ToolExecutionService.newVirtualThreadPerTaskExecutor`（JEP 444：虚拟线程不继承
  inheritable ThreadLocal）上运行 → rag 路 enabled 态必 CONTEXT_MISSING。
- **影响**：正式 RAG 检索链在工具生产线程模型下整体不可用；隐式 Holder 依赖同时是
  跨线程身份错位风险源。
- **修复**：新增 `retrieve(query, AuthContext)` / `search(request, AuthContext)` 显式重载
  （null 身份 fail-closed 抛 CONTEXT_MISSING；policy 缺失 fail-closed；
  谓词复用 `andWithAccess(business, auth)`）；`FaultManualSearchTool.viaRag` 从受控 ctx 键
  取 auth 显式委托；**旧重载原样保留**（HTTP 同步链零迁移）。
- **验证**：`RagAuthContextPropagationTest` A1/A1b/A2/A3/A4/A5。核心对抗夹具：
  请求线程 `RequestContextHolder` **预先污染伪造身份 USER-B/TENANT-B**——旧实现必炸，
  修复后成功且谓词=T-A（同时证明跨线程可用与零 Holder 回退）。

## R03-02b（P1，扫描新增）授权异常被吞成 BACKEND_FAIL —— 已修复 @ `7c2197e`

- **文件**：`tool/FaultManualSearchTool.java`（原 L121-125 `catch (Exception)`）
- **根因**：R03-02 修复后显式重载抛出的 `AccessDeniedException` 会落入
  `catch(Exception)→BACKEND_FAIL 5000`，违反任务书 §8「授权失败≠后端故障」。
- **修复**：`catch (AccessDeniedException)` 单独分支→DENIED 4030（contextFailure=true），
  置于通用 catch 之前。
- **验证**：A3 锁（POLICY_BROKEN→DENIED 非 5000，且 `verify(vectorStore, never())`
  证明 fail-closed 无过滤检索绝不下发）。

## R03-03（P1）T2 数据源静默降级 —— 已修复 @ `7c3f730`

- **文件**：`knowledge/KnowledgeProperties.java`、`application.yml` L112-114
- **根因**：`tool-data-source` 判定「非 rag 即 corpus」，拼写错误/未知值静默走语料辅助链；
  yml 注释「非法值按 corpus 处理」= 把降级写成设计。
- **修复**：`@PostConstruct validate()` 值域封闭 `{corpus, rag_vector_store}` 之外启动期
  fail-fast；enabled 访问且取值 corpus → 构造 WARN「辅助链非正式 RAG」；
  yml 注释同步改口径（教训条款：注释承诺与运行行为不一致即缺陷）。
- **验证**：M10 用例 + 启动实证（fail-fast 不误伤默认值路径）。

## R03-04（P1，证据缺口）权限矩阵与 Top-K 前过滤无行为锁 —— 已闭合 @ `c3b4a85` + IT

- **修复**：`PermissionMatrixM1M10Test`（十行裁决真值表 + fake VectorStore 捕获实收
  `SearchRequest.filterExpression` 值级断言）；真实 PG 差分证明（见
  integration-test-report.md）：**不可见行占全局首位时 topK=1 过滤检索仍返回可见行**
  ——后处理过滤在此数据序下必 EMPTY，非空 ⇔ 谓词在 SQL WHERE（LIMIT 之前）生效。

## R03-05（P1，证据缺口）无真实模型选工具证据 —— 已闭合 @ `0d5bf4e`

- **修复**：`harness/R03E2EIT.java` 真实 deepseek-flash + 真实 PG + 生产
  `RemoteAiChatService.chatWithTools` 循环全链（见 e2e-tool-calling-report.md），
  R18=PASS，跨租户诱饵零泄漏。

## R03-06（判定非缺陷 + 护栏）FunctionToolCallback 直连执行体是否绕过边界

- **扫描对象**：`tool/ToolRegistry.java` 两个 FTC lambda 直接委托 `tool.search/query`，
  不经 `ToolExecutionService.execute` 的校验/剥离/审计。
- **裁决（非缺陷）**：①生产唯一消费面 = `DeepSeekChatAdapter.requestToolOptions`
  硬编码 `internalToolExecutionEnabled(false)`（D45 R-G3 不可让渡支点），框架自动执行
  管理器永不触碰 callback.call；②运行循环显式调 `executionService.execute`
  （RemoteAiChatService L305-307）；③main 码零 `ToolCallbackProvider` Bean（chat-client
  autoconfigure 只聚合 Provider，无漂移通道）。
- **护栏（防未来回退）**：`ToolCallbackBoundaryGuardTest` 2 用例锁 internal=false 与
  装配面 Schema 原文；D48 端点接线纪律沿袭「禁建包裹 ToolRegistry 的 Provider」
  （R02 §3 加固条款生效中）。
