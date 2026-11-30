# D47_state_R03 —— Tool Calling 权限链路与会话隔离修复轮（one 仓 · M4-Java）

- 轮次：R03（缺陷整改轮）｜日期：2026-11-30｜基线锚：`891d530`（R02 终提交）
- 触发：用户上传《D47-R03 缺陷整改任务书》并指令整改
- 扫描面：T1 会话读取路径 / rag+document 双检索服务身份来源 / ToolContext 传播链 /
  配置封闭面 / 权限矩阵证据 / 真实链证据（任务书五项全属实 + 新增发现 R03-02b、R03-06）

## 1. 问题结论

**两项 P0（跨用户会话读取、虚拟线程身份丢失）+ 两项 P1（授权异常吞没、配置静默降级）
修复并有行为锁；两项证据缺口（权限矩阵/Top-K 前过滤、真实模型链）以真库差分与真模型
E2E 闭合；一项判非缺陷加护栏（FTC 边界支点）。终态全量 194/194 F0E0S0。**

安全硬门槛 R2/R3/R4/R5/R6/R9/R10/R11/R12 **全 PASS**；真实运行门槛 R17 PASS、
R18 PASS（真模型）、R19 PASS（真库）。

| ID | 级别 | 修复提交 | 验证锚 |
|---|---|---|---|
| R03-01 会话归属缺失 | P0 | `1e27ddb` | X2/X3 never() getContextWindow 锁 |
| R03-02 虚拟线程身份丢失（双处） | P0 | `7c2197e` | A1 Holder 污染反证夹具 |
| R03-02b AccessDenied 吞成 5000（新增发现） | P1 | `7c2197e` | A3 DENIED 非 BACKEND_FAIL |
| R03-03 数据源静默降级 | P1 | `7c3f730` | M10 + 启动实证 |
| R03-04 矩阵/前过滤无锁 | P1 证据 | `c3b4a85`+`0d5bf4e` | M1-M10 + IT topK=1 差分 PASS |
| R03-05 无真实模型证据 | P1 证据 | `0d5bf4e` | E2E PASS（modelCalls=2，诱饵零泄漏） |
| R03-06 FTC 绕过边界（判非缺陷） | — | guard `0d5bf4e` | internal=false 支点三重结构锁 |

## 2. R1-R20 验收表（四态）

| 编号 | 项 | 态 | 证据 |
|---|---|---|---|
| R1 | 本人会话访问 | PASS | X1 |
| R2 | 他人会话 DENIED（读取前） | **PASS** | X2 |
| R3 | 不存在会话统一拒绝 | **PASS** | X3 |
| R4 | 显式传播不依赖 Holder | **PASS** | A1/A1b |
| R5 | 身份缺失 fail-closed | **PASS** | A2 |
| R6 | 权限服务缺失 fail-closed | **PASS** | A3 |
| R7 | 模型身份伪造无效 | PASS | A4 + E2E toolCallsFromModel |
| R8 | 仅复用现有检索链 | PASS | design-decisions §4（零复制零新依赖） |
| R9 | Top-K 前过滤 | **PASS** | IT preTopKProof |
| R10 | 租户隔离（真数据） | **PASS** | IT R10=true |
| R11 | 部门隔离（真数据） | **PASS** | IT R11=true |
| R12 | 设备隔离（真数据） | **PASS** | IT R12=true |
| R13 | 返回严格白名单 | PASS | E2E 信封逐键=六字段（R01 C07 锁沿袭） |
| R14 | 四态错误语义区分 | PASS | A3/Y 组/exception 语义表沿袭 |
| R15 | 原有测试全过 | PASS | 172 沿袭零禁用 |
| R16 | 新增测试全过 | PASS | 22 新增全绿（194 总） |
| R17 | Spring 启动 | **PASS** | Started 6.717s+端点 200+端口清 |
| R18 | T2 真实模型链 | **PASS** | e2e-tool-calling.json |
| R19 | pgvector 集成 | **PASS** | it-pg-vector-isolation.json |
| R20 | Git 证据可查 | PASS | 六段提交本地可查（未 push 属纪律非缺陷） |

## 3. 扫描过、判非缺陷（防过度修复）

- R03-06（见 defect-analysis §R03-06）；
- E2E 首轮 modelCalls=3（模型拆双检索）=行为波动，闸逻辑正确覆盖；
- r01 evidence 文件 M 态=测试重算回写设计（禁手编），随 ⑤ 入库非污染；
- 任务书建议包名 rag//integration/：按 §12.2 授权沿用现约定。

## 4. 测试首跑红灯（如实）

①X/A 编译错 2 类（any 歧义/包私有）；②A2 mock 自证夹具错误；③E2E 首跑取证面缺失
（obsOff）判 FAIL——链本身首跑即通。主码全部无责，详见 r03/test-matrix.md §首跑红。

## 5. 预算终账

mvn test **6**（计划≤4，+2=R03-06 guard 追加后重全量；日志 r03-{xa,xa2,a3,xam,full-1,full-2}）｜
启动 **1/2**｜远程模型 **5/6**｜PG 连接 **5**（计划≤4，+1=E2E 取证重跑）｜在线 schema 写 0｜表终态 0 行×2 复核。

## 6. 验证结果

- **已执行并通过**：六项代码修复、X4+A6+M10+G2=22 新用例、全量 194/194、启动冒烟+端口
  清理、真 PG 差分 IT、真模型 E2E、清理复验（表 0 行）、六段提交中前五段。
- **未执行**：push（纪律禁）；D48 端点接线（范围外）。

## 7. 提交链

`1e27ddb → 7c2197e → 7c3f730 → c3b4a85 → 0d5bf4e → ⑥docs（本 state 所属提交）`，不 push。

## 8. 本轮最重教训（跨轮沉淀）

**「回归绿≠链路真」的升级版：取证面本身要先自证**。E2E 首跑链全通却判 FAIL，因为
审计器被装配成静默态——**证据缺失与证据为假同等危险**；harness 的观测装置
（日志 appender/捕获器/断言判据）必须与生产链同等对待、先行验证。
另一条：真库差分判据要选「补位不可混淆」的最小可见集（USER-A 仅 1 行可见使 topK=1
成为充要判据）——好判据让 SQL 语义无需日志即自证。
