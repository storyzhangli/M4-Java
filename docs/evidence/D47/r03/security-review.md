# D47-R03 安全评审（security-review）—— §13.4 十二问逐项

每问=结论 + 代码证据 + 测试/集成证据。

1. **模型是否可以伪造 userId？**
   不可。T2 schema `additionalProperties:false`（D45 冻结原文，逐字节锁 C04）；边界
   `ToolExecutionService` 五禁剥离先行（identity 字段进 `ignoredIdentityKeys` 审计后删除）；
   授权身份唯一来源=服务端 ctx 键 `TOOL_CTX_AUTH_CONTEXT`。
   证据：A4 用例（谓词恒=T-A，伪造字段不进谓词）+ E2E 实收 tool 调用参数仅
   `{query,documentId,topK}`（e2e-tool-calling.json toolCallsFromModel）。

2. **模型是否可以伪造 tenantId？**
   同上路径封死；且伪造值即使入 Map 也仅进 argsDigest 审计面，不进权限代数。
   证据：A4 + IT R10（跨租户行 USER-A 永不可见）。

3. **虚拟线程是否依赖 RequestContextHolder？**
   不依赖。R03-02 修复后工具链走 `retrieve(query,auth)/search(request,auth)` 显式参数。
   证据：A1 夹具=Holder 预污染伪造身份 TENANT-B 下全链成功且谓词 T-A——若有任何
   Holder 回退点，此断言必红。

4. **AuthContext 缺失是否 fail-closed？**
   是。显式重载 null 身份抛 CONTEXT_MISSING（`AccessDeniedException` 族）→工具映射
   DENIED 4030；向量面零调用。证据：A2（真实实例断言，非 mock 自证）。

5. **AccessPolicyService 缺失是否 fail-closed？**
   是。enabled 态 provider 缺席→POLICY_BROKEN 上抛→DENIED 4030（contextFailure=true），
   绝不折叠 BACKEND_FAIL/EMPTY；`verify(vectorStore, never())` 证明无过滤检索绝不下发。
   证据：A3。

6. **会话读取前是否验证归属？**
   是。R03-01 修复：`rebuildProjection` 在任何历史读取动作前调
   `requireOwnedSession(auth.userId(), sessionId)`。证据：X2/X3 的
   `never() getContextWindow` 锁——阻断的是读取本身，不是读后丢弃。

7. **不同租户数据是否隔离？**
   是。谓词 tenantId 键 + IT 真库：USER-A 集无 B1、USER-B 集无 A1（对称）。
   证据：it-pg-vector-isolation.json `R10_tenant=true`。

8. **不同部门数据是否隔离？**
   是。IT：USER-A 不见 A2（D-B），ADMIN-A 可见。证据：`R11_dept=true`。

9. **不同设备数据是否隔离？**
   是。IT：USER-A（DEV-A）不见 A4（DEV-B）。证据：`R12_device=true`；
   M5 缺标签行双向不可见 `M5_missingTenantDenied=true`。

10. **权限过滤是否在 Top-K 前生效？**
    是（结构证明）。不可见行 B1 占全局相似度首位时，topK=1 过滤检索仍返回可见行 A1；
    后处理过滤在该数据序下必 EMPTY。非空 ⇔ WHERE 在 LIMIT 前。
    证据：`preTopKProof=PASS`（top2Unfiltered=[IT-B1,IT-A1]，top1FilteredUserA=[IT-A1]）
    + M 组值级谓词捕获。

11. **FunctionToolCallback 是否可能绕过执行边界？**
    现状不可能（裁决 R03-06）：internal 执行硬编码 false + 循环显式 execute + 无
    Provider Bean。回退风险已护栏：G1/G2 测试（guard 类），改 true 或加 Provider 消费即红。
    残余风险登记：D48 端点接线时禁建包裹 ToolRegistry 的 Provider（known-limitations）。

12. **工具返回是否泄漏内部 metadata？**
    不泄漏。输出白名单六字段（chunkId/documentId/section/page/excerpt/similarity，
    R01 C07 冻结）；excerpt≤400 字；payload≤6000B；tenant/dept/device 三键**不出现在**
    返回信封（仅进 SQL 谓词侧）。证据：E2E toolResponsesToModel 实收 JSON 逐键=白名单集，
    且跨租户行根本不进命中集。

## 审计面复核（本轮新增证据）

E2E TOOL_CALL 审计行 22 键全量落证（traceId/authzMode=ENABLED/callerTenant=T-A/
argsDigest/resultCount=1/outcome=SUCCESS…），callerUser 为受控派生值非模型输入。
R01 冻结值零改动复核：denyCode=4030/5000/4001/5002、TOP_K_CAP=5、EXCERPT=400、
RESULT_BYTES=6000、DOCUMENT_ID 三值枚举、schemaSha16=fd51cb5a84afce85 —— 全部保持。
