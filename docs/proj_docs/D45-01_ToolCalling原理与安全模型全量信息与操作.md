# D45-01 Tool Calling 原理与安全模型全量信息与操作（one 仓 · M4-Java）

> 定位：M4 阶段（Tool Calling，Day 45–54）首轮 **设计评审轮（design-gate）** 的全量知识资产与操作记录。本轮 `src/main` Java 零改动，交付=四件套契约（工具目录/JSON Schema/权限·副作用矩阵/评审决议）+ M4 冻结基线重建。证据链权威=`docs\evidence\D45\r01\`，状态=`iteration_records\D45_R01_state.md`。

## 1. 核心概述

**是什么**：Tool Calling（工具调用）= LLM 按声明式契约（name/description/inputSchema）输出**调用意图**，由应用端校验、授权、执行并把结果回流对话的机制。Spring AI 1.1.8 的框架事实（javap 实证）：`ToolCallback.call(String)` 入出皆 String、`ToolDefinition.inputSchema()` 即 JSON 文本、`ToolMetadata` **仅** `returnDirect()`——风险级/副作用/超时/字段白名单**框架一概不管**，全部必须由应用端自建，这正是本轮「安全模型」的设计重心。

**为什么**：RAG v3（D44）解决「答什么」；Tool Calling 解决「做什么查询」。一旦模型能触发外部执行，安全面从「输出文本」升级为「行为代理」——OWASP GenAI 2026 的 LLM03 Excessive Agency / LLM06 Unbounded Consumption 全部在此面展开。

**核心不变式**：**模型提供调用意图，应用端才是安全决策与执行边界。** 本仓的技术支点=`ToolCallingChatOptions.internalToolExecutionEnabled=false`（框架把工具执行权交回应用）。

## 2. 本仓契约四件套（实测数据）

| 资产 | 关键数值 | 机器验证 |
|---|---|---|
| `tool-catalog.json` | 4 工具×12 字段；T1=get_device_status(R1/DERIVED/5s)、T2=search_fault_manual(R1/AVAILABLE/5s)、T3=query_maintenance_ticket(R2/MISSING/8s)、T4=query_spare_part(R2/MISSING/8s) | 断言 G1–G6 |
| `schemas\*.schema.json` ×4 | JSON Schema 2020-12；additionalProperties:false；**零身份字段**（tenantId/deptId/role/deviceScopes/userId 全禁） | 断言 A1–A10，40/40 |
| `permission-matrix.csv` | **288 格**（4 工具×4 角色×同/跨租户×dept 三态×device 三态）ALLOW=52 / DENY=236 / **跨租户 ALLOW=0** / DENY 全 4030 | 脚本现算+内置硬断言 |
| `side-effect-matrix.csv` | 4×6=24 格全 NONE（DB 写/向量写/建单派单/远程模型/远程 rerank/消息投递） | 附机器断言依据 6 行 |
| `tool-audit-schema.json` | TOOL_CALL 事件 20 键；六不写；argsDigest=SHA-256 前 12；缺失 null 不填 0 | 断言 B1–B4 |
| `timeout-budget.json` | Σdeadline=26000 ≤ 30000 预留制内；最坏 56000 ≤ 60000 totalDeadline；重试放大 2×8000+200 ≤ 30000 | A/B/C/D 四不等式脚本代入 |

**校验总账**：自写结构断言器 v1.3 → **50/50 全绿**；诚实边界=未做 draft 2020-12 官方 meta 校验（本机无 jsonschema/ajv，声明在 `validation-protocol.json`）。

## 3. 底层原理：为什么这样设计

1. **身份绝不取于模型参数**（H2）：`toolInput` 是模型自由生成物——把 `tenantId` 放进 Schema 等于把门禁钥匙交给不可信方。所以 Schema 层「无身份字段」+ 执行层「同名键忽略」+ 裁决层「AuthContext 快照」构成三重闭合；A1 对抗推演证明任何路径都无泄漏面。
2. **`PermissionScope` 第四消费点**（D4）：D39 代数 USER=`tenant eq ∧ (dept eq ∨ '*') ∧ (device ∈ scopes ∨ '*')` 已在向量 Filter/关键词逐 chunk/文档级三处共用防漂移；工具若另写判定分支=制造第四个「差不多」实现——三处能对齐的前提是第四处也只调用不重写。
3. **数据源三态诚实**（H4）：T1 的「状态」实际只是对话投影（`DeviceInformation` 无 status 字段、无台账表），若伪装台账，模型会基于幻觉状态生成生产决策。MISSING 工具照样出契约（设计完整性）但执行体默认禁用+审计 `dataOrigin=MISSING` 可发现。
4. **T4 收缩而非扩面**：库存/价格无数据源且属「生产性结论」诱导字段——无真实数据时收缩契约面（REJECT 内化），禁以夹具冒充。
5. **超时不等式嵌套**（H5）：工具预算不是独立数字，必须嵌在 `modelTurn + Σ toolDeadline ≤ totalDeadline` 里——否则韧性配置形同虚设，LLM06 从时间维度击穿。

## 4. 执行流程（设计轮操作线）

```
P0 基线复核（17 项吻合）→ mvn 首跑 108+2F+1E → 熔断 6
  → 定界：骨架迁移连坐（测试源 d45- 字面量 vs 资源 d44- 物理名）
  → 用户裁决方案 B → FIX-D45-001（git mv 目录+9 文件+SHA 清单再生）
  → 复跑 115/115+6/6 → d45 manifest 重建（锚 1575f0a，352+35）
  → 归一化哈希证明 352/352 语义等价（M3→M4 无隐性改写）
P1 契约 → P2 矩阵 → P3 预算/审计/失败语义 → P4 防御+推演+决议
P5 架构图 → 终核（387/387 drift=0、O14 演练 diff=0）→ 双文档 → state → 单提交
```

## 5. 配置与开关事实（实扫）

- `ACCESS_ENABLED=false`（默认）→ A5 条件项：工具层沿用门禁跳过语义+审计 `authzMode=DISABLED`；生产准入前必须 true 并重放矩阵（T-COND-5）。
- `AI_MODE=mock`；RERANK/HYBRID/FAULT_INJECTION/SYNC_RETRY/ONE_EMBEDDING 默认全关；本轮零远程零在线写。
- 端口 8080 / 应用名 `d45_SpringAI`；构建**必须进模块目录** `D45\D45_TC_PASM`（M4 根无聚合 pom，实扫勘误）。

## 6. 常见问题与陷阱（本轮新增实证）

1. **迁移体测试字面量与资源名断裂**：机械 d44→d45 替换触及测试源但未改名资源 → 首跑即红。教训：**任何搬家提交必须全量测试后才能当骨架**。
2. **PS 函数 return 空 ArrayList 被枚举展开成 null**：断言收集全丢。解法：全内联 `[void]$list.Add()`。
3. **`-creplace` 双引号替换串中 `$_` 被变量展开**：把脚本替换成自嵌套损坏。解法：改文件用单引号 here-string 或整文件重写。
4. **`$j.$schema` 解析为变量**：JSON Schema 保留键需 `$j.'$schema'` 引号键。
5. **矩阵格数别心算**：4×4×2×3×3=**288**（生成器内置断言抓到了手算 144 的错）。
6. 既有纪律仍有效：`-creplace` 大小写敏感、`@($null).Count=1`、import≠index、JDBC 42.7.11 精确 jar、PG 密码 User env。

## 7. 层级树（背诵版）

```
D45 R01 Tool Calling 原理与安全模型
├── 不变式：模型=意图，应用端=决策与执行边界
│   └── 支点：internalToolExecutionEnabled=false
├── 四件套（本轮全部可机器校验）
│   ├── tool-catalog：4 工具×12 字段（R1×2 / R2×2）
│   ├── schemas×4：2020-12 / addProps:false / 零身份字段（A8）
│   ├── 权限矩阵 288 格：ALLOW 52 / DENY 236 / 跨租户 0 / 4030 全覆盖
│   └── 副作用矩阵 24 格：全 NONE + 断言依据
├── 三设计域
│   ├── 超时：Σ26s ≤ 30s ≤ 60s（B 断言）+ 重试 ≤2 无读超时重试（D）
│   ├── 审计：TOOL_CALL 20 键 · 六不写 · argsDigest · null 保留
│   └── ToolContext：4 常量键 · 受控类型 · 判型 fail-closed · 同名键忽略
├── 三态数据源：T2 AVAILABLE(3×8) / T1 DERIVED / T3,T4 MISSING(默认禁用)
├── 防御映射：LLM01 三段分离 · LLM03 只读+代数 · LLM06 四数值线 · LLM08 白名单
└── 基线工程：FIX-D45-001(B 方案) · manifest 1575f0a · 387/387 drift=0 · 归一化哈希 352/352
```

## 8. 操作手册（复现入口）

```powershell
# 校验重放
& 'E:\AI\project\AI-Learning-one\M4-Java\docs\temp_docs\D45\d45_validate-contracts.ps1'
# 矩阵/预算/O14/manifest 生成器（同目录）
d45_gen-matrices.ps1 ; d45_gen-timeout-budget.ps1 ; d45_gen-fixture-manifest.ps1 -Mode Verify ; d45_gen-freeze-manifest.ps1
# 回归（必须进模块目录）
cd E:\AI\project\AI-Learning-one\M4-Java\D45 ; mvn -B -o test -pl D45_TC_PASM
```

## 9. 官方溯源

- 《Tool Calling :: Spring AI Reference | Spring AI 工具调用》：https://docs.spring.io/spring-ai/reference/api/tools.html （本仓签名另以 javap 实证）
- 《ChatModel Tool Calling :: Spring AI Reference | ChatModel 工具调用》：https://docs.spring.io/spring-ai/reference/api/tools/chatmodel-tool-calling.html （`internalToolExecutionEnabled` 应用端边界依据）
- 《JSON Schema Specification (Draft 2020-12) | JSON Schema 规范》：https://json-schema.org/specification
- 《OWASP Top 10 for LLM Applications 2026 | OWASP 生成式 AI 应用十大风险》：https://genai.owasp.org/top-10-for-llm-applications-2026/ （2026 版编号 LLM01/03/06/08，禁与 2025 版混用）
- 《Spring Boot Reference — Web Servlet | Spring Boot Web MVC 参考》：https://docs.spring.io/spring-boot/3.5/reference/web/servlet.html （Servlet 同步执行模型下工具阻塞语义）
- 《PostgreSQL JDBC Driver — Documentation | PG JDBC 驱动》：https://jdbc.postgresql.org/documentation/ （42.7.x SCRAM；本机必用 42.7.11）

> 本轮是设计轮：**「工具已可端到端工作」的任何表述均不成立**；契约可执行性属 D46。
