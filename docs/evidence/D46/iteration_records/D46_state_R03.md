# D46_state_R03 —— 重大缺陷扫描修复轮（one 仓 · M4-Java）

- 轮次：R03（修复轮）｜日期：2026-11-29｜基线锚：`3405b68`（R02 终提交）
- 触发：用户指令「one 仓库，已经迭代完成的 D46 项目，进行扫描，修复存在的所有重大缺陷」
- 扫描面：tool 包 13 件全量精读 + RemoteAiChatService 循环体 + adapter 两件 + access 代数 + observability；测试面影响逐一核对（X2/X4/X5/Samples/Contract 断言口径）

## 1. 问题结论

**发现重大缺陷 6 项（另 1 项 evidence-chain 级、1 项轻微），全部修复并以 7 条新行为锁固化；全量回归 148/148 F0E0S0（141 既有 + X6×3 + R03×4）。**

| ID | 级别 | 缺陷 | 根因 | 修复 | 锁 |
|---|---|---|---|---|---|
| FIX-1a | **重大** | `chatWithTools` `while(true)` 无轮次上限 | 执行层 priorCalls 闸只限执行次数，不终止模型往返；模型每轮回 toolCalls=无界外呼（成本失控/死循环） | `MAX_TOOL_ROUNDS = maxToolCallsPerTurn+1`（=5）轮次闸，越界 WARN 显式止环 | X6 两用例（无界场景调 5 次模型/执行 4 次即止；正向两轮不误伤） |
| FIX-1b | **重大** | traceId 缺键时审计落字符串 `"null"` | `String.valueOf(traceIdValue)` | `instanceof String` 才采信，缺键传 null | X6.missingTraceIdPropagatesNull |
| FIX-2 | **重大** | unknown/未实装工具审计 **toolName 恒记 `get_device_status`** | audit 取 `meta.toolName()` 固定 T1，与请求名脱钩——任意高危名冒充合法工具通过审计查询（H6 忠实性） | `audit()` 增 actualToolName 覆写；unknown 分支落实际名（riskLevel 等元数据面维持 T1 记录，语义=name 不可知） | R03.unknownToolAuditNameFidelity |
| FIX-3 | **重大（数据可达）** | SUCCESS payload 遇投影字段含 `\n`/`\t`/控制符时为**非法 JSON** | 手写 `quote()` 仅转义引号/反斜杠；字段源自用户消息抽取（多行粘贴必然触发），坏 JSON 直接回注模型且 resultBytes 失真 | 完整 JSON 字符串转义（`\b\t\n\f\r\"\\` + `\u00xx`） | R03.projectionControlCharsStayValidJson（readTree 往返断言） |
| FIX-4 | **重大（契约偏差）** | argsDigest 宣称「规范化 SHA-256 前 12」实为**键序保留** | `canonical()` 仅 Jackson 树重序列化——等价参数（键序不同）指纹不同，审计复算性/排重失效 | TreeMap 排序递归（与 `ToolInputValidator.canonicalize` 同语义） | R03.argsDigestOrderIndependent（同参异序相等 + 异参不等反向锁） |
| FIX-5 | **重大（预算语义）** | BACKEND_FAIL 重试第二枪**重享满额 deadline** | 重试调用 `runWithDeadline(call, effectiveDeadline)` 而非剩余——单工具实际预算 2×5000ms，违背 catalog「单工具 deadline=5000」总预算语义 | 第二枪只给 `remaining = deadline − 已耗`；remaining≤0 不重试（保持首枪终态） | R03.retryUsesRemainingDeadlineBudgetOnly（旧行为下此用例得迟到 SUCCESS 假通过） |
| FIX-6 | **重大（evidence-chain）** | O-D46-6：`core.autocrlf=true` 且无 `.gitattributes` | fresh checkout smudge 统一改写行尾 → C04 类「逐字节 + 绝对 SHA」断言漂移 | 仓根新增 `.gitattributes`：`*.json/*.jsonl/*.schema.json/docs/evidence/**/d46-table-fixtures/**` 全部 `-text`（blob 现状=LF，规则与现状零差异，仅禁未来改写；本指令即授权） | `git ls-files --eol` 复验（提交前） |
| FIX-7 | 轻微 | `deadlineExecutor` 无生命周期关停 | — | `@PreDestroy shutdownNow()` | 回归全量 |

## 2. 非缺陷裁决（扫描过、判不修，防过度修复）

- **maxMessageLength 未入 chatWithTools**：长度守卫在 Controller 接入层（ChatController L74/ChatStreamController L93），D46 未新增端点、服务层非攻击入口——非缺陷；**D47 端点接线时必须复用该守卫（转登记）**。
- **TIMEOUT 首枪不重试**：D45 冻结语义（retryOnReadTimeout=false），X5 锁在位。
- **样例再生 diff=仅 durationMs**：运行产物每次测试再刷的壁钟抖动字段；4 样例 argsDigest/traceId/键值零变化（程序化逐字段比对实测）——FIX-4 对存量证据零破坏。
- **PermissionScope 指纹跨 JVM 稳定**：record + Set.copyOf（String hash 确定），X3 72 格 replay 已证。

## 3. 测试与兼容影响

- 既有 141 用例**零修改零弱化**全绿；X5 backendFailRetriesBounded（瞬时 stub）在总预算语义下行为不变（remaining≈5000 仍重试 2 次）。
- 新增 `X6LoopGuardTest`（3 用例，Remote 循环双闸+null 语义+正向不误伤）与 `R03FixVerificationTest`（4 用例，FIX-2/3/4/5 行为锁）。
- X6 首跑 3 Error 根因=测试键值含 "mock" 子串被 `validateCredential` 防呆拦截——**服务面正确行为**，改测试键（非弱化断言）后绿。
- 测试构造形态经 javap 实证修正：1.1.8 `AssistantMessage` 3/4 参构造为 protected，公版入口=`builder()`；`DeviceInformation.getObservedSymptoms()` 返回 `Set<String>`。

## 4. 预算终账

mvn test **3/3**（首跑=测试代码编译诊断、二跑=防呆拦截诊断、终跑=全量 148/148）｜重启 0/4｜真实模型调用 0｜在线写 0。

## 5. 验证结果

- `mvn -o test`：**148 run / F0 / E0 / S0，BUILD SUCCESS**（logs\D46\r03-final-regression.log）。
- 定向面（r03-directed-2.log）：R03Fix 4/4、X5 7/7、X2 7/7、X4、Samples 全绿——修复未破坏任何既有语义。
- digest 兼容实据：committed 样例 + R02 链输入均单键，新旧 canonical 恒等（4/4 样例 argsDigest 无 diff）。

## 6. 诚实声明

「已执行并通过」：8 项修复、7 条新锁、全量回归、样例逐字段比对、gitattributes eol 复验。「已执行但首跑失败（测试代码自身，非主码）」：X6 构造签名两处 + 测试键命名。「未执行」：在线复跑（本轮零在线需求，R02 链证据口径不变：其 argsDigest 4f2c… 在新 canonical 下逐字节同值）。「遗留」：O-D46-5（attempt/retryCount 双键收敛，评审线 D47）、O-D46-7（ACCESS=true 在线重放，等凭据表）、O-D46-3/T1 端点接线。O-D46-6 **本轮关闭**（FIX-6）。

## 7. FIX-6 修订与提交链说明（终态）

- **首版全量 -text 副作用（自纠）**：`*.json/*.jsonl/docs/evidence/** -text` 让「测试每次再生的证据件」blob 从 i/lf 漂到 i/crlf（本仓 Windows 测试输出 CRLF 工作区，-text 禁 add 归一）——R01/R02 基线是 i/lf，属回归。修订=**收窄为仅两类非再生契约件**：`*.schema.json -text`（C04 两侧原件，D45+D46 双向覆盖）+ `d46-table-fixtures/** -text`（FIXTURE-SHA256.txt 文件级哈希对象）；随后 `git add --renormalize` 恢复证据 blob LF 基线（终态实测：audit-samples/protocol/verify 全部 i/lf，两 schema 文件 attr/-text 且 i/lf w/lf）。测试再生证据的断言面=JSON 解析级，checkout 行尾改写不破坏；绝对 SHA 断言对象（schema）已被 -text 锁死。O-D46-6 关闭语义不受影响。
- **提交链**：`2ed279c`（主码+测试+gitattributes 首版，由用户于两轮之间手动提交，内容与我方工作区一致，保留不重写）→ `102b537`（state/protocol/docs/样例再刷）→ `61e163d`（FIX-6 修订+renormalize）。三轮均未 push。
