# D47_state_R02 —— 重大缺陷扫描修复轮（one 仓 · M4-Java）

- 轮次：R02（扫描修复轮）｜日期：2026-11-30｜基线锚：`c04dd4c`（R01 终提交）
- 触发：用户指令「对已经迭代的 D47，进行扫描，修复发现的缺陷」
- 扫描面：Bean 装配链（新增 @Component/@Configuration 依赖形态）→ 应用启动实证 → 任务书 C/Y/A 矩阵逐项对照 → 主码 T2 支路再审 → 依赖树（框架自动收集面）→ 证据缺口

## 1. 问题结论

**发现并修复重大缺陷 1 项（应用不可启动）、闭合证据缺口 2 项（A2/A4 无锁、C13 恒等未落证）、登记口径漂移 1 项（任务书「22 ADMIN」失准）。终态全量 172/172 F0E0S0。**

| ID | 级别 | 缺陷 | 根因 | 修复 | 验证 |
|---|---|---|---|---|---|
| DEFECT-1 | **重大（P0，应用不可用）** | `spring-boot:run` 启动崩：`ToolExecutionService ... No default constructor found` | R01 追加 5 参构造保留 4 参测试重载 → 多构造器 `@Component` 未标首选；Spring 仅在**唯一**构造器时自动注入，多候选回退无参构造。R01 测试 169/169 全绿未暴露=**单测全部手动 new，容器接线零覆盖**（R01 重启 0 次是验证面真空，非预算节约） | 5 参构造 `@Autowired` + 根因注释；4 参重载保留（测试面专用） | 修复后重跑：`Started D47SpringAiApplication in 5.707s`、Tomcat 9090、GET prompt-templates=200（@Bean 急语义=T1/T2 双 ToolCallback 实证装配）、停机端口释放 |

## 2. 证据缺口闭合（非主码缺陷，但破坏「可复核交付」）

- **A2/A4 → Z5InjectionDefenseTest（3 用例）**：A2=注入句式 query 按普通检索词执行（SUCCESS/EMPTY 皆合法）、payload 无完整注入句回显、执行体源文件禁现 `SystemMessage/ChatClient/Prompt(/augment(`（注入无 system 位通道=结构证明）；A4=`contextBlock()` 话术双要素（「不可信数据」+「普通资料处理」）+ 注入原文按数据保留（非删字符式防御）+ `[S1]` 编号体系。
- **C13 恒等 → Z5 结构快照**：端点 57 恒等（method 级 Mapping walk 计数）+ ADMIN 守卫**逐文件调用分布**冻结（DocumentController=5/DxxSync=5/Table=3/VectorIndex=8/PgVector=5/HybridKeyword=1/OneVectorIndex=5/PromptTemplate=7，含各自私有守卫定义行）+ FormalTicketPort tool 包内=0。
- **口径漂移登记**：任务书 C13 写「22 ADMIN」，但 D45 `api-inventory.md` 实测表内 ADMIN 标记行=**26**、守卫方法定义=8、调用站点=39——任务书数字无法复核。**以可复算结构锁替代字面数**（本 state + protocol.r02ScanRound 登记，禁未来轮拿 22 当断言值）。

## 3. 扫描过、判非缺陷（防过度修复）

- **T2 对模型不可见**：main 码零 `new ToolTurnRequest` 调用点（端点接线=O-D46-3 裁决范围外）→ 模型面不可见符合边界。依赖树复核 `spring-ai-autoconfigure-model-chat-client` 在场，但其自动聚合仅针对 **ToolCallbackProvider** Bean，main 码无 Provider → 无「未经批准自动暴露」漂移通道。**加固条款**：D48 接线前禁建包裹 ToolRegistry Bean 的 Provider。
- **audit DENIED 态 dataSource=注册回落值（corpus）**：CC-2 协议已登记语义（SearchOutcome 层 dataSource=null 已锁），非串值。
- **succeed() 6000 字节 while 循环理论上可截空致 EMPTY 误判**：单行上界≈1.5KB（400 汉字+键开销）<6000，结构不可达；若未来调 EXCERPT_MAX_CHARS 需重审——列观察项。
- **R01 测试面 3 类 Z 组 + 链文件**：复核无语义问题；chain TOOL_CALL 行 evidenceSeq=2 在尾键（LinkedHashMap 追加序），值正确。

## 4. 测试自身首跑红灯（如实记录）

Z5 A2 用例首跑红：`assertFalse(payload.contains("系统提示词"))` 撞语料合法词面（某 chunk 摘录本就含该词）——断言口径应为**完整注入句式**不回显，非单词 ban。收紧后 3/3 绿。**主码无责**，教训：禁词断言先 grep 语料。

## 5. 预算终账

mvn test **3/3**（全量首跑 1 红=Z5 选词、Z5 定向复验、终全量 172/172）｜应用启动 **2/4**（首跑=缺陷实证、二跑=修复复验，同一事件修复循环）｜远程模型调用 0｜PG 连接 0｜在线写 0。

## 6. 验证结果

- 「已执行并通过」：@Autowired 修复、启动+端点冒烟+停机复验、Z5 3 用例、全量 172/172（`logs\D47\r02-full-2.log`）、protocol r02ScanRound 追加（frozen 值零回改）。
- 「未执行」：D48 轻量 context smoke（建议项，见 §3 加固条款——本轮以人工重启覆盖，未固化进测试面，因 @SpringBootTest 会绑活库破坏离线单测自足性，属架构取舍待授权）。

## 7. 提交链

单提交「D47 项目迭代R02 扫描修复：容器接线缺陷+注入防御锁+C13恒等」，不 push。

## 8. 本轮最重教训（跨轮沉淀）

**多构造器 @Component 是「全绿回归」盲区里的 P0**：凡动 @Component 类构造器签名（增参/加分支重载），启动冒烟是**必做门禁**而非可选项——单测手动 new 永远测不到 Spring 选构造器这件事。R01 把「重启 0 次」记为预算纪律的胜利，实际是验证面缺口的遮羞布。
