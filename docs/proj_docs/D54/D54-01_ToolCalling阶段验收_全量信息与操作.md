# D54-01 Tool Calling 阶段验收 · 全量信息与操作

> 段骨架依本代任务书 §9.1（八段措辞每代不同，核验 D51/D52/D53 文档须换用各自 §9 判据）。
> 本文所有数字均为**现算**并带指针，注释与实测冲突时以实测为准。

---

## 1. 概述

### 1.1 本代定位

D54 是 **Tool Calling 阶段验收轮**，不是新功能轮。任务书 §0.1 定性：main 面与 D53 等价是应然结果，
本代的价值在于**把 D53 的单测级证明升为「真容器 + 真 HTTP + 真 MySQL/PG 回读」的证据层级**。

| 维度 | D53（前代） | D54（本代） |
|---|---|---|
| 证明层级 | `@SpringBootTest(webEnvironment = NONE)` + MockMvc standalone（全仓 4 件均为 NONE，`RANDOM_PORT` 命中 0） | **真 Tomcat + 真 8080/随机端口 + 真 HTTP + 真库回读**（本代净新增） |
| 基线用例 | 621 / 0F / 0E / 0S | 621 复现 + 新增 **73**，盘上合计 **694** |
| 库面 | MySQL 可达；PG 记 BLOCKED | MySQL 复连 + **PG 改判可达**（环境变更） |
| 交付 | 功能实现 + 质量报告 | **验收报告 + 可复现演示包 + 接口工具目录 + ADR** |

### 1.2 三条需求与完成态

| 需求 | 交付 | 判定 |
|---|---|---|
| ① 演示链路端到端可跑通 | `r01\e1-demo-chain.md/.jsonl`、`r01\demo\` 三件、真容器 + 24 次真 HTTP | **PASS（部分）**，末环 `NOT RUN` |
| ② 六场景 E1–E6 逐条取证 | `r01\e1..e6` 六件 + 四码判定表 | 4 项 PASS / 2 项端到端 NOT RUN（机制性不可达，见 §7.3） |
| ③ 验收报告 + 目录 + 演示包 | `r01\tool-calling-acceptance-report.md`、`r01\api-tool-catalog.md`、`r01\demo\` | **PASS** |

### 1.3 链路图（同源版，与验收报告 §3.1 同口径）

```mermaid
graph TD
    A["HTTP 请求 Authorization Bearer"] --> B["AuthContextFilter 五态判定"]
    B -->|"CREDENTIAL_MISSING / INVALID / EXPIRED / DISABLED"| C["AccessDeniedException"]
    C --> D["GlobalExceptionHandler 折成 200 + code=4030 + 同一文案"]
    B -->|凭据有效| E["Controller requireAdminActor"]
    E -->|"角色非 ADMIN"| C
    E -->|ADMIN| F["TicketApprovalService.decide(draftId, action, actor)"]
    F -->|"ALREADY_DECIDED / SOURCE_STATE_INVALID / DRAFT_EXPIRED / DRAFT_NOT_FOUND"| G["DENIED + 审计行"]
    F -->|合法| H["ALLOWED：draft_status 改终态 + 审计行"]
    H --> I[("MySQL ai_db：one_ticket_draft / one_ticket_approval_audit")]
    G --> I
    D --> J[("审计库侧回读：CONTEXT_MISSING / ANONYMOUS / DENIED")]
    J --> I
    K["ToolRegistry 六工具元数据"] --> L["ToolExecutionService 编排 + ToolConcurrencyGate"]
    L --> M["ToolOutcome 七值：SUCCESS / EMPTY / DENIED / TIMEOUT / INVALID_ARGS / BACKEND_FAIL / DISABLED"]
```

---

## 2. 架构与端到端链路拓扑

### 2.1 模块与规模（现算）

| 项 | 值 | 口径 |
|---|---|---|
| 模块 | `D54\D54_ToolCalling_SA` | 目录实测（模块名非 `D54_TTLAFR`，见 §7.1 迁移教训） |
| 测试件 | 88 件 / 75 java（+ 本代 e2e 7 件） | `src\test` 递归 |
| 控制器 | **21** 件（窄）/ 22（宽，差集唯一 = `ControllerAccessLogAspect.java` 7,086B AOP 切面） | `*Controller.java` 字面 glob |
| 端点 | 方法级 **59** / 含类级 **80** | 双口径，路由前缀统一 `/api/v1` |
| 受管理守卫端点 | **24 / 59**（直调 4 + 经私有守卫方法 20；含路径变量 9） | 花括号配平 + 剥字符串字面量 |
| 工具 | 6 件，schema 名 = `<toolName>.schema.json` | `src\main\resources\tools\schemas` |

### 2.2 证据拓扑（本代新增的层级）

```
mvn 单测层（621 继承）
   └── e2e 层（73 新增）
          ├── @SpringBootTest(webEnvironment=RANDOM_PORT) ×4 上下文（properties 逐字相同 → 命中 Spring 上下文缓存）
          ├── TestRestTemplate → 真 Tomcat
          ├── JDBC 直连 ai_db → 前后状态回读（非仅 SQL 执行成功）
          ├── JSONL 逐条落盘 → docs\evidence\D54\r01\e2e-http-transcript.jsonl
          └── 真容器取证（独立于 mvn）：三开关组合 × 三次起停 × 24 次 HTTP
```

### 2.3 表面对账拓扑

```
本模块 @TableName 声明 16 张
   ├── 12 张命中真库（含本线 one_ 族 6 张）
   └── 4 张为 d54_* 代际表 —— 真库不存在
          └── 真库实存 dNN_ 族 24 张（D39 1 + D40–D44 各 5），D45 起改走 one_* 前缀
                 └── 族级虚引用面 10 代 × 4 表 = 40 个引用点（D100）
```

---

## 3. 原理（Tool Calling 编排 + 四层治理闸 + 审批隔离）

### 3.1 Tool Calling 编排

工具元数据的**唯一真值源**是 `src\main\java\com\zl\d54\tool\meta\ToolRiskMetadata.java`（不是 schema，不是注释）：

| # | toolName | risk | sideEffect | deadLine 数据源 | deadlineMs | 字段数 |
|---|---|---|---|---|---|---|
| T1 | `get_device_status` | R1 | NONE | `DERIVED` / conversation_projection | 5000 | 7 |
| T2 | `search_fault_manual` | R1 | NONE | AVAILABLE / corpus | 5000 | 6 |
| T3 | `query_maintenance_ticket` | R2 | NONE | MISSING / conversation_projection | 8000 | 11 |
| T4 | `query_spare_part` | R2 | NONE | MISSING / corpus | 8000 | 6 |
| T5 | `query_spare_stock` | R2 | NONE | AVAILABLE / spare_stock_table | 8000 | 10 |
| T6 | `create_ticket_draft` | R2 | **DRAFT_ONLY** | AVAILABLE / ticket_draft_table | 5000 | 10 |

**schema 不是名称的可信载体**：6 件均为 JSON Schema 封闭形态（顶层键 `$schema,$id,title,description,type,properties,required,additionalProperties`），
**顶层无 `name` 字段**；名称唯一可信载体是 `$id` 末段（实测 5 件 title 为 `<名> inputSchema`，仅 `create_ticket_draft` 是裸名）。
6 件 schema 的 `enum` 在允许值位命中 **0**，故「零 `enum=APPROVED`」类断言属空洞假 0（H63）。

`ToolDescriptor.java`（7,453B / 154 行）承载开关与账目：L52 `ENABLED_KEY_NONE=""`（T1/T2 无开关，恒开）、
L55-57 T3/T4/T5 键、L63 草稿键、L65 TTL 键、T1..T6 分别 L68/77/86/95/104/113、L151 `hasEnabledKey()`。

### 3.2 四层治理闸

| 层 | 载体 | 本代实测要点 |
|---|---|---|
| 身份层 | `AuthContextFilter`（L89/93/104/106/109 分派） | 五态：`CREDENTIAL_MISSING 6 / EXPIRED 3 / DISABLED 3 / INVALID 2`（R05 日志频次） |
| 授权层 | `ControllerAccessLogAspect` + `AccessProperties`（L20-43） | `denyCode=4030`，**不在 `ResultCode`**（其值为 4001/4031/4040/4090/4091/5001/5002/5003/5000/5030） |
| 执行层 | `ToolExecutionService` + `ToolConcurrencyGate.java:40` | `DEFAULT_MAX_IN_FLIGHT = MAX_TOOL_CALLS_PER_TURN`（**派生**而非字面 4） |
| 账目层 | `ToolChain` 墙钟 | `TOOL_CHAIN_MAX_WALL_MS=29000`（5000+8000+8000+3000+3000+2000−1000 派生，继承 D53 定档） |

### 3.3 审批隔离（模型不能自行批准）

三重隔离，本代逐重都取到实证：

1. **端点零 `@RequestBody`**：控制器签名只含 `@PathVariable String draftId` + `HttpServletRequest`，无任何身份/角色入参 →
   客户端伪造 `{"role":"ADMIN","actorUserId":"someoneElse"}` 被**构造性忽略**（NEG-15 实证：审计行仍记 `actor_role=USER / DENIED / ADMIN_REQUIRED`）。
2. **身份只从 `Authorization` 头取**：`AccessProperties.java:25-27` 固定 `"Bearer "` 前缀 + `AccessTokenHasher`（SHA-256 UTF-8 → 64 位小写 hex），
   与 `one_auth_principal.token_sha256` 比对。
3. **服务层角色判定**：`TicketApprovalService.decide()` 的 `ADMIN_REQUIRED` 分支 + `recordAuthDenied()`（L305）落审计。

`4031 APPROVAL_UNAUTHORIZED` 的可达面（本代精确定性）：控制器 `requireAdminActor` 先抛 `AccessDeniedException` → 被 advice 折成 4030，
故 **4031 在 HTTP 面不可达，只在服务层 `decide()` 可达**（DEF-Z2）。

---

## 4. 核心代码与配置（含开关矩阵）

### 4.1 七项开关（yml 锚行现算，409 行 / 24,776B）

| 键 | 默认 | yml 锚 |
|---|---|---|
| `app.access.enabled` | **false** | L377 `${ACCESS_ENABLED:false}` |
| `app.ai.mode` | mock | — |
| `app.ticket.draft.enabled` | **false** | L285 `${TICKET_DRAFT_ENABLED:false}` |
| `app.ticket.approval.ttl-seconds` | 86400 | L296 |
| `app.ticket.approval.audit-required` | true | L297 |
| `app.tool.t3/t4/t5.enabled` | **false** | L259/261/263 |
| `app.datasource.pgvector.enabled` | **true** | L304（唯一默认 `true`） |
| `app.hybrid.enabled` | **false** | L352-358，**无 `matchIfMissing`** → 默认态 `HybridSearchController` 不注册 |

### 4.2 演示开关矩阵

```powershell
# PowerShell 7
$env:JAVA_HOME = 'D:\SoftwareInstall\JDK\JDK21'
$env:ACCESS_ENABLED = 'true'        # 否则鉴权链整段不生效
$env:AI_MODE = 'mock'                # 零密钥零费用（真模型需 A-35 授权）
$env:D54_TOOL_KB_SOURCE = 'corpus'   # 语料库路径在本机不存在
$env:D54_TOOL_T3_ENABLED = 'true'; $env:TOOL_T4_ENABLED = 'true'; $env:TOOL_T5_ENABLED = 'true'
$env:TICKET_DRAFT_ENABLED = 'true'
mvn -f E:\AI\project\AI-Learning-one\M4-Java\D54\pom.xml spring-boot:run -pl D54_ToolCalling_SA --no-transfer-progress
```

三条硬提醒（任务书 §7.1）：`ACCESS_ENABLED=false` 时鉴权链不生效；`KB_SOURCE=corpus` 时工具走语料库分支不产真链路；
`AI_MODE=mock` 时零真实模型调用。

### 4.3 本代 main 侧改动（4 件，全 L2 需求驱动）

| 文件 | 改动 | 依据 |
|---|---|---|
| `application.yml` | L279 / L309 注释键名统一到 `PG_VECTOR_PASSWORD`（**L311 实际占位符一字未动**）；24,780 → 24,776B | A-34（命中面实测 4 处，非 D101 记的 3 处） |
| `application-local.yml.example` | L34 键名统一 | 同上 |
| `PgVectorStoreProperties.java` | L11 类注释键名统一 | 同上 |
| `logback-spring.xml` | L14 `LOG_HOME` 默认 `M3-Java/logs` → `M4-Java/logs`；L5 注释 M2→M4；L10-13 整改留痕 | 发现一（跨线泄漏，已加 `CFG-10` 机器锁） |

---

## 5. 执行流程（E1 逐步）

| 步 | 动作 | 实测 |
|---|---|---|
| 1 | `demo-preflight.ps1` 校验 27 项 | 未注入开关 FAIL 7 项 / 注入后 **PASS exit 0**（双向实跑） |
| 2 | 起容器 | `Started D54SpringAiApplication in 8.566 seconds`；`Tomcat started on port 8080`；Hikari `mysql` 池连上 `ai_db`；`Get-NetTCPConnection -LocalPort 8080 -State Listen` = 1（**KP56 四要素齐**） |
| 3 | 管理员批准 `D54E2EDRAFT0001` | 200 / `code=200` / `data.status=APPROVED`，`outcome=DENIED` 计数 0 |
| 4 | 无凭据批准 `0002` | 200 / `code=4030` / 文案同一次 |
| 5 | 非管理员（USER）批准 `0002` | 200 / `code=4030` / `ADMIN_REQUIRED`（**非 4031**） |
| 6 | 管理员驳回 `0002` | 200 / `REJECTED` |
| 7 | 对 `0001` 再批准 + 再驳回 | 两次均 `code=4090 / ALREADY_DECIDED` |
| 8 | 不存在草稿 `0004` | `code=4040 / DRAFT_NOT_FOUND` |
| 9 | 过期草稿 `0005` | `code=4091 / DRAFT_EXPIRED` |
| 10 | 库侧回读 | 行数**恒定不变**、终态未被后续非法请求改写；审计新增 `ALLOWED 2 / DENIED 8` |

---

## 6. 验证（六场景四码 + 目录对账）

### 6.1 四码判定

| 场景 | 开关组合 | 判定 |
|---|---|---|
| E1 演示链 | ACCESS=true + mock + corpus + T3/T4/T5=true + DRAFT=true | **PASS（部分）**；末环真模型与工具直调 **NOT RUN** |
| E2 权限 | 同上 | **PASS** |
| E2 默认态反证 | 七开关全部未设 | **PASS**（并推翻 D102 前提） |
| E3 EMPTY vs BACKEND_FAIL | mock + 工具开关半开 | 单测 **PASS** / 端到端 **NOT RUN** |
| E4 工具失败 | 同上 | 单测 **PASS** / 端到端 **NOT RUN** |
| E5 幂等 | DRAFT=true + TTL 86400 | **PASS**；`idempotentHit` 字段位 **NOT RUN** |
| E6 拒绝与守卫 | audit-required=true | **PASS** |
| 演示录屏 | — | **NOT RUN（Agent 无录屏能力）**，禁以截图冒充 |

### 6.2 测试执行留痕

| 轮 | 结果 |
|---|---|
| R01 冷态 | 621 / F3 / E36 / S1 → 逐项归因全为夹具与迁移所致（§7.1） |
| R02 重定锚 | 621 / F1 / E0 / S0（仅剩 pom 锚，**拒绝改锚即过**，先做依赖面集合对账） |
| R03 基线终局 | **621 / 0F / 0E / 0S / 01:22**（权威） |
| R04 随机类序 | 621 / 0F / 0E / 0S / 53.301s |
| R05 / R05b / R05c | 新增件三轮，红点全归因到本代新测试自身判据（§7.2 八处），改后复跑逐轮转绿 |
| 全量终局 | 见 `r01\mvn-test-R01-final.log` 与状态件 §1（不以「应该过」充当 PASS） |

### 6.3 目录对账（每项标相等性，禁悄悄改锚）

| 锚 | 注释/前代 | 现算 | 判定 |
|---|---|---|---|
| 端点 | 59 | 方法级 59 / 含类级 80 | **相等** |
| 控制器 | 21 | 21（宽 22） | **相等**（差集唯一） |
| 受守卫端点 | 7 | **24** | **不相等——本代自纠**（尺子三版 7→15→24） |
| `requireAdmin` 字面量 | 16 次 | 子串 16 / 词界 14 | **相等**（两口径不同，D105） |
| `ToolOutcome` 值 | 7 | **7**（文本正则恒 6 → 改反射） | **相等**（口径修正） |
| `audit_id` 长度 | 40 | **35**（`AA-` + 32hex） | **不相等——实测** |
| `@Test` | 621 | 621 / 623 / 624（三口径，D110） | **相等**（mvn 权威 621） |
| 跨线表 | 禁增长 | `d43_admin_audit` 121 行全停 2026-11-26 | **本轮零写入 PASS** |
| `.gitignore` | 覆盖明文件 | `:40 /docs/temp_docs/` + `:41 /logs/*` 命中 | **PASS**（H60） |

---

## 7. 注意事项与风险

### 7.1 迁移与夹具的六个坑（本代实测）

1. 机械替换代际字样会**连带改掉模块名**（`D53_TTLAFR` → 实际目录 `D54_ToolCalling_SA`），造成 8 件 11 处路径错。
2. `-replace` 在 PowerShell **默认大小写不敏感**，会把 `D53` 换成 `d54` 造出假差异；比对必须用 `-creplace`。
3. 哈希漂移不能直接改锚：先做「行集差集 + 反向归一重算」证明漂移全部由 `$id` 代际 token 造成（T5 件把 `zl.d54` 还原成 `zl.d52` 后哈希恰等于写死的 D52 基准 `e1119b58…`）。
4. 夹具清单必须随内容重算（D97 同型）：`s10` 传单元素配对数组被展平成字符串，触发按字符全局替换污染 `FIXTURE-SHA256.txt`；未猜测恢复，按盘上实算重建 → **9/10 与 D53 逐字相同**，仅 `fixture-truth.json` 真漂移（`9a00bc72…` → `ff5c8022…`）。
5. 一个 **NUL 字节**就能让 Read/Edit 把整个 `.java` 判为二进制拒改，必须按字节清。
6. 改注释前先确认无字节/行数硬编码锚（`24780`、`Files.size(*yml)` 命中 0），否则注释改动即破锚。

### 7.2 端到端测试自身的八处口径错（首轮必红）

`TestRestTemplate` 包名；发 String body 默认 `text/plain` → 415 → 被兜底 advice 折成 5000；
工具件实为 `<名>.schema.json` 且无 `name` 字段；`audit_id` 35 非 40；`dbTruth` 整串形态；
`CLASS_MAP` 少 `Pattern.MULTILINE` 致恒 0；`ToolOutcome` 末位常量无尾逗号致文本正则恒 6；
`4030` 不在 `ResultCode` 而在 `AccessProperties.denyCode`。

**教训（本代新增取证纪律）：单测通过 ≠ 端到端通过；端到端首轮红点须逐条判「是夹具错还是系统错」——八处全是夹具/判据错，零系统缺陷。**

### 7.3 结构性不可达（写进文档而非掩盖）

扫 59 条端点**不存在任何工具直调入口**（`Mapping("...tool|invoke|execute...")` 零命中），
`MockAiChatService#chatWithTools` L191-198 显式不选工具，全仓无 `fault.inject` / `injectFault` / `FAULT_INJECT` 配置键。
故 E1 末环、E4 工具注入、E5 `idempotentHit` 字段位在 HTTP 面上**机制性不可达**，只能 `NOT RUN`。
打通需 A-35（真模型，涉费用与不确定性）或解禁「仅测试 profile 的工具直调端点」——后者属新增端点，违反 §6 相关性预裁与 H59。

### 7.4 虚表族 / PG 键名 / 真模型 / 录屏四条边界

| 边界 | 结论 |
|---|---|
| 虚表族（D100） | 4 个 PO 指向不存在的 `d54_*`（`AdminAuditPO.java:19` 等），审计/同步/抽取臂写入必然失败；处置属 Q2，建议优先修迁移规则（否则 D55 又漂一位） |
| PG 键名 | 统一方向为 `PG_VECTOR_PASSWORD`（命中面 4 处），**不动 L311 实际占位符**；旧记「命中 74」无原始命令留痕、现算 21（源码面）/ 36（含 target）两种口径均不可复现 → **作废** |
| 真模型不确定性 | 本代零真模型调用、零 API 费用（`cost\r01-cost-ledger.jsonl` 现算 usage 全 0） |
| 录屏边界 | Agent 无录屏能力，**能力边界如实声明**，交付「能力边界 + 台本 + 机器转录 + 前置自检」替身包，禁以截图冒充（H61） |

### 7.5 部署前置（本代最重要的一条运维结论）

**默认态下 24 个受管理守卫端点中 22 个一律放行**（`getIfAvailable()==null → 跳过`，注释自证为设计意图），
唯审批两端点 fail-closed 回 4030。故生产启用必须 `ACCESS_ENABLED=true`（`two-line` 同族遗留项）。

---

## 8. 交付台账与指针

| 类 | 件 | 路径 |
|---|---|---|
| 验收报告 | `tool-calling-acceptance-report.md` | `docs\evidence\D54\r01\` |
| 接口/工具目录 | `api-tool-catalog.md`（14,287B / 125 行） | 同上 |
| 演示包 | `demo-script.md`（10,043B / 172 行）、`demo-run-transcript.jsonl`、`demo-preflight.ps1` | `docs\evidence\D54\r01\demo\` |
| 六场景证据 | `e1..e6` 六件 md + 对应 jsonl | `docs\evidence\D54\r01\` |
| 对账 | `verify\{table,catalog,guard,endpoint,authz,default-state,fixture}-reconcile.md` + `db-snapshots.md` + `closure-scan.md` | `docs\evidence\D54\r01\verify\` |
| 探针 | `probe\{demo-matrix,pg-password-key-audit,d43-audit-growth,kp67-scan}.md` + `d54-protocol.json` + `access-params.json` + 三份 transcript | `docs\evidence\D54\probe\` |
| 状态件 | `D54_state_R01.md`（§10 十二节） | `docs\evidence\D54\iteration_records\` |
| 技术文档 | `D54-01`（本文）/`D54-02`/`D54-03` | `docs\proj_docs\D54\` |
| 测试代码 | `e2e\` 7 件（U1–U6 + support） | `D54_ToolCalling_SA\src\test\java\com\zl\d54\e2e\` |
| 脚本留痕 | `D54-s01..s33`（**禁自动删**） | `docs\temp_docs\D54\` |
| 日志 | `mvn-test-R01..R05*`、`boot-r01`、`boot-r02-default` | `logs\D54\` |

**未闭合项**：见 §6.2 全量终局行与验收报告 §4.4 待拍板清单（Q1–Q7 + A-35/A-37 授权）。
