# D45-02 ToolCalling 安全模型设计评审与实施指南（one 仓 · M4-Java）

> 定位：面向 D46 实现轮与后续迭代的**实践指南**——怎么用本轮契约、每步验收什么、哪些红线不能碰。全量知识面见 D45-01；数值权威一律指向 `docs\evidence\D45\r01\`。

## 1. 六阶段速览 → 实践要点

| 阶段 | 本轮结论 | D46 落地动作 |
|---|---|---|
| 契约定义 | 4 Schema 全断言绿（50/50） | 原样注入 `DefaultToolDefinition.builder().inputSchema(<json text>)`——**不要手抄**，脚本读文件 |
| 权限模型 | 288 格矩阵、跨租户 ALLOW=0 | 工具执行体**只允许**调 `PermissionScope.of/matches`；新增判定分支=评审事故 |
| 超时预算 | Σ26000≤30000、56000≤60000 | 执行体内计时器消费 deadlineMs；禁新增 `app.ai.resilience` 外的超时键 |
| 审计 | TOOL_CALL 20 键白名单 | `ToolAuditRecord` 沿 ModelCallRecorder 同族序列化；实现后加键=先改契约过评审 |
| 失败语义 | 五类封闭 {4001,4030,5000,5002}+EMPTY=200+DISABLED 显式态 | 新增码段=熔断；DISABLED 禁冒充 EMPTY |
| 注入防御 | 四面映射+二次注入三层兜底 | excerpt 只进 tool-result/user 位（单测断言）；toolDescription 冻结哈希入 manifest |

## 2. D46 开工检查单（按序执行）

1. `git diff --stat HEAD -- D45/D45_TC_PASM/src` 起点核对 = 仅 FIX-D45-001 已提交态；manifest `r01\freeze-manifest-d45.json` 复算 drift=0 后才动码。
2. 首落 **T2 search_fault_manual**（唯一 AVAILABLE）：FunctionToolCallback 编程式（评审 R-G2 裁决，@Tool 注解式已否决——理由：自定义 Schema+扩展元数据+防类型外泄）。
3. `internalToolExecutionEnabled=false` 装配：模型回吐 tool_calls → 应用端手动驱动循环（官方 ChatModel Tool Calling 文档路径）。
4. ToolContext 播种：`TOOL_CTX_*` 常量类先落（4 键、受控类型、判型 fail-closed 单测先行）。
5. T1 DERIVED 投影：`DeviceInformationExtractor` 结果映射 + `origin=CONVERSATION_PROFILE` 断言。
6. T3/T4 注册但禁用：DISABLED 显式回断 + `dataOrigin=MISSING` 审计断言。
7. 回归三连：115/115 继承不回退（新增测试类另行计数）→ 端点仍 57（工具不是 HTTP 端点！若实现把工具暴露成 Controller=违反 H3）→ 矩阵单测化（288 格中抽样 ≥40 格写成 PermissionMatrixTest，全格仍由 CSV 证据承载）。
8. L5 真实臂（模型选对工具/参数幻觉率）：**须 O3 授权**，未授权前任何「工具选择正确率」表述禁用。

## 3. 评审条件项台账（关闭计划）

| 条件 | 内容 | 关闭轮次 | 授权需求 |
|---|---|---|---|
| T1-COND-1 | origin=CONVERSATION_PROFILE 实现断言 | D46 | 无 |
| T1-COND-2 | 设备台账（状态枚举/时间戳）建模 | D46+ | 🔒属主链改动 |
| T3-COND-3 | 禁建单/派单实现断言（Disabled 范式继承） | D46 | 无 |
| T3-COND-4 | 历史工单表建模 | D46+ | 🔒DDL |
| COND-5 | T3/T4 默认禁用开关 | D46 | 启用时🔒 |
| T4-COND-6 | 库存/价格永久不入本工具 | 永久 | 新开工具须全评审 |
| T-COND-5 | 生产准入：ACCESS_ENABLED=true+矩阵重放 | 上生产前 | 🔒环境变更 |
| O12 | 拒绝面机器码统一贯通至工具面 | D46 | 无 |
| O2 | 测试库隔离 | D46 | 🔒DB 变更 |

## 4. 红线速查（违反=评审作废）

1. Schema 出现 tenantId/deptId/role/deviceScopes/userId → 安全熔断（A8 会红）。
2. MISSING 数据源被表述为可用 / 夹具数据进生产语义 → 诚实性熔断。
3. 工具经 Controller 暴露成 HTTP 端点（57 变了）→ H3 熔断。
4. 为工具另写权限判定 / 新拒绝码 / 新超时配置键 → 分别违反 D4/H6-沿用/D5。
5. 「已端到端可用」在 D46 前出现于任何文档 → 违反任务书溯源纪律。

## 5. 本轮踩坑教学（独立定位方法）

- **首跑测试红怎么定界**：先分类（Failures vs Errors vs 计数缺口）→ 计数缺口找 @BeforeAll 类（1 计 7 缺=8 用例类装载崩）→ 报错文案里的**加载路径**与磁盘 `Test-Path` 对照 → M3 原仓同文件 grep 对照（迁移连坐 vs 本体坏的分水岭）。本轮全程 20 分钟闭环。
- **断言器先行**：设计轮写校验器时先跑一个**已知会挂**的用例（本仓 A1 首挂暴露 `$j.$schema` 变量展开、G1 前的 144 心算错暴露断言价值）——断言器本身也要被对抗测试。
- **改名类修复的波及面公式**：物理名 grep + 内容引用 grep（fixture-truth 内部 file 字段）+ 清单再生 + 归档路径声明四处逐一过；本轮 fixture-truth.json 已被迁移改好，靠**全量 grep 才发现只剩物理名滞后**，避免了过度改名。

## 6. 溯源

框架签名以本机 jar javap（JDK21 `javap.exe -cp spring-ai-model-1.1.8.jar -public ...`）实证为准，官方文档辅助：
- 《Tool Calling :: Spring AI Reference | Spring AI 工具调用》 https://docs.spring.io/spring-ai/reference/api/tools.html
- 《ChatModel Tool Calling :: Spring AI Reference | ChatModel 工具调用》 https://docs.spring.io/spring-ai/reference/api/tools/chatmodel-tool-calling.html
- 《OWASP Top 10 for LLM Applications 2026 | OWASP 生成式 AI 应用十大风险》 https://genai.owasp.org/top-10-for-llm-applications-2026/
- 《JSON Schema Specification (Draft 2020-12) | JSON Schema 规范》 https://json-schema.org/specification
