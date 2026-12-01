# D48 权限测试报告（§6.2 需求③硬交付）

> 取证性质：全部数字来自本轮 surefire 运行产物（run4，226/226 全绿），证据文件为运行落盘非手编（H10）。
> 生效性声明：模块默认 `ACCESS_ENABLED=false`，本报告声称的是**判定代数与代码路径真实执行**，
> 不声称生产鉴权已启用（H10；端到端 HTTP 臂挂授权面，见 §4 限制）。

## 1. A 组越权用例（真臂，T3ExecutionTest/T3BoundaryTest）

| 用例 | 场景 | 期望实测 | 锚点 |
|---|---|---|---|
| A-01 | 同用户跨会话读候选 | 仅本会话可见（store 键空间隔离） | `A-01 同用户跨会话` |
| A-02/KP7 | B 身份读 A 会话 | `4030`（非 5000 非 200 空），`entriesOf` **never()**（拒绝先于读取） | `A-02/KP7 真臂` |
| A-03 | 跨租户 | `4030`，禁返部分结果（payload 无 items） | `A-03 跨租户` |
| A-04/H2 | 模型伪造 `ownerId`/`sessionId` | 七禁剥离记 `ignoredIdentityKeys`，绝不进执行体入参 | `A-04/H2 模型伪造` |
| A-05 | 身份缺失 fail-closed | enabled 态缺 AuthContext=`DENIED`，禁降级匿名读（HTTP Filter 层受控臂沿袭迁移件） | `H2 fail-closed` |

## 2. T3 矩阵 72 格逐格重放（禁静态推导冒充）

- 数据源：D45 `permission-matrix.csv` T3 切片 **72 行**（289=1 表头+288 格=4 工具×72 自洽，本轮实读）。
- 重放方式：格坐标→真 `PermissionScope.of + matches` 代数（X3-T1 同构映射，零自造判定分支）。
- 产物：`r01\verify\x3-t3-permission-matrix-replay.json`。
- 实测结果：**mismatch=0；ALLOW=13（USER 4 + ADMIN 9）；DENY=59；跨租户 ALLOW=0；DENY 行 code 列全 4030**；矩阵 code 值域实测 {200,4030}。
- 执行链补充：`T3MatrixReplayTest.t3DenyPathCarries4030InRealExecution` 证明 DENY 面在真实执行体落 4030（非纸面）。

## 3. 候选专属六新维度（§6.2②逐类落点）

| 维度 | verdict | 码 | 落点与依据 |
|---|---|---|---|
| 同用户跨会话 | DENY（他会话不可见） | EMPTY 语义 200 | A-01；store 会话键空间（D4 不跨会话承诺） |
| 跨用户 | DENY | **4030** | A-02；`requireOwnedSession(owner,sessionId)` 抛 IAE→failure，读取 never |
| 跨租户 | DENY | **4030** | A-03；同归属门禁向量（owner 归属蕴含租户隔离） |
| 跨部门 | dept=OTHER 且 USER → DENY 4030；ADMIN+dept=OTHER → ALLOW（200 族） | 4030/200 | 矩阵重放 USER/SAME/OTHER/* 行 DENY、ADMIN/SAME/OTHER 三行 ALLOW（x3-t3 json 可查） |
| ticketRef 不在本会话候选集 | NOT_FOUND 语义（EMPTY 族） | 200（非失败） | Y-02；reason=TICKET_REF_NOT_FOUND，禁与存储异常混淆（H9） |
| 满额重调（第 4 次 T3） | 显式拒绝并审计 | **5002**（RESOURCE_GUARD，非 HTTP 码语义） | D10；`sameToolSubCapFourthCallDenied` 不进执行体+审计 attempt=1 |

## 4. 审计面四类+各 ≥1 实证（`r01\audit-samples\`）

SUCCESS / EMPTY / INVALID_ARGS(4001) / DENIED(4030) / **DISABLED（本轮新增）** 五条 22 键样本；
DISABLED 样本关键字段实测：`toolName=query_maintenance_ticket, riskLevel=R2, deadlineMs=8000, dataOrigin=MISSING, errorCode=null, resultCount=null`（禁空结果伪装成功位全部落对）。
六不写扫描 0 命中（无原文/身份明文/密钥/堆栈/PII/当轮消息）。

## 5. 限制与未执行声明（四态诚实）

- **HTTP Filter 端到端 4030 真臂：NOT RUN**——受 `ACCESS_ENABLED=false` 默认态与 d45–d48 代际凭据表未建约束（D47 遗留继承）；启用臂须用户授权，登记 state 后续任务。
- 真实模型 tool_calls 选工具面：NOT RUN（本轮预算 0，L5 分层禁 mock 冒充，如实挂账）。
