# D48_state_R01 —— 工单查询与详情只读工具（one 仓 · M4-Java）

- 轮次：D48-R01｜日期：2026-12-01（周二）
- 基线锚（本轮 HEAD 实值）：起始 `71e25cf66c926f6e0fb03294c4d8303711c60dbf`（「D48 项目基础骨架」）→ 本轮 7 段提交至 `34b6bb1`（未 push）
- 工作区 porcelain：**0 项**（`git status --porcelain` 实测，日志目录 `logs\D48\` 已 gitignore 不入库）

## 1 问题结论

D48 需求（T3 只读工单查询与详情工具）已在**零建表、零契约破坏**前提下完成实施：
单工具双视图 `query_maintenance_ticket` + 注册表式分派（D9）+ 三态开关（D6）+ 同工具子上限（D10），
终态实测 **mvn test 226 用例全绿（0 Failures / 0 Errors / 0 Skipped）**；启动冒烟 3/3 PASS；
权限 T3 切片 72 格逐格重放 mismatch=0。

## 2 实扫发现表（引用任务书 §0 实测值 + 本轮复验）

| 项 | 任务书基线 | 本轮实测 | 复验方式 |
|---|---|---|---|
| HEAD 祖先链 | …891d530→f436522→1e13ad3→**71e25cf** | 一致 | `git log --oneline` |
| main .java | 366 | **368**（+`MaintenanceTicketTool`+`TicketCandidateStore`） | 目录计数 |
| test .java | **0**（测试连坐第 4 次复发） | **45**（41 迁移+4 新增） | 目录计数 |
| `tool` 包 | 14 件 | **16 件** | 目录计数 |
| 端点 Mapping 注解行 | 57 | **57**（20 文件分布表见 endpoint-inventory） | 本轮正则重扫 |
| `requireAdmin` 触点 | 任务书列 5 文件 | **8 文件**（另证 HybridKeyword49/OneVector65/PromptTemplate57）→ D8 清单不全 | 本轮实扫 |
| 工单表 | MySQL 全库 `%ticket%/%workorder%/%spare%/%inventory%` = **NONE**；d45–d48 代际表全未建 | **维持 NONE**（本段未新建任何表/DDL） | `MySqlProbe48b` + 本轮不重复连接 |
| 工单 ID 符号 | 候选 DTO 无 id/ticketNo | **0 命中**（`ticketId\|ticketNo\|TK[0-9]{12}` 复扫，KP5 双次） | 本轮正则 |
| T3/T4 Schema | classpath 仅 2 件 | T3 **已迁入**（SHA=82EAC28F…E8FF）；T4 未迁（D7 最小改动） | `Get-FileHash`+用例 |
| `TOOL_ENABLED` 开关 | 全模块零命中（C-5 空头） | **本轮补** `app.tool.t3.enabled` + yml 节 | 实扫+yml |
| 串仓禁词 12 token | — | D48 全产出 **0 命中**（29 目标件正则自验） | 本轮自验 |

## 3 偏差裁决落码（D1–D10 逐条）

| ID | 裁决 | 实现位置 | 验证锚 |
|---|---|---|---|
| D1 | 对外契约名不变，Java 侧双方法、运行面**单工具双视图**；详情标识经 `deviceSerial` 参数位承载 `CAND-<12hex>`（恰过冻结 pattern，零契约扩展） | `MaintenanceTicketTool#query` 分派 | `T3ExecutionTest` D1 两例 + `T3ContractTest` C-01 |
| D2 | 工单域=候选投影（`dataOrigin=MISSING`），**不建表** | `TicketCandidateStore`（内存 LRU：单会话 50 条丢最旧/200 会话） | `store 容量` 用例；H1 由零 Mapper/DataSource 构造保证 |
| D3 | 笔记 §七 `TK[0-9]{12}` 判教学态，**禁照搬** | 全仓无 TK 生成路径 | KP5 复扫 0 命中 |
| D4 | `ticketRef="CAND-"+sha256(规范化 symptomSummary\|deviceModel\|faultCode)` 前 12hex + `ticketRefType=SESSION_PROJECTION`，禁称 ticketId | `MaintenanceTicketTool#ticketRefOf` | `D4 ticketRef`（确定性/形态/碰撞三断言） |
| D5 | `confidenceLevel` 双源组装；不可得=显式缺省+`missingInformation` 标注，**禁假 HIGH** | 投影位判 null | `Y-08/D5` |
| D6 | 补 `D48_TOOL_T3_ENABLED:false`，false 态回 `DISABLED` 显式断言（禁静默空） | `query` ①段前置（先于身份与读取） | `Y-06/D6` + `probe/kp6` + 审计样例 `d48-audit-disabled` |
| D7 | T3 迁入、T4 不顺手迁 | `resources\tools\query_maintenance_ticket.schema.json` | `probe/kp3-schema-sha.txt` |
| D8 | 双口径留痕（端点 57 + requireAdmin 调用点清单），禁历史数字 | `r01\endpoint-inventory.md` | 本轮实扫 8 文件 |
| D9 | 实装判定改**注册表式**（禁三级硬编码叠加） | `ToolExecutionService` L73 `Map<String,ToolInvoker>`、L114–120 | `D9 恒等`×2（表外名显式 5000 + T1 支路 mock 计数=1） |
| D10 | T3 同轮子上限 ≤3，总闸 4 不动；禁改 D45 预算件 | `MAX_TICKET_CALLS_PER_TURN=3` + 边界前置 | `D10 子上限`（第 4 次 5002 不进执行体+审计 attempt=1）；不等式 `30000+(3×8000+1×5000)=59000≤60000` 入协议件 |

**§10 五项拍板**：用户未答，全部按任务书主裁执行（不建表 / 不扩双工具名 / 保留 confidenceLevel 双源 / 不并 D47 遗留 / 不补 .gitattributes）。

## 4 验收表（C/A/Y 三组 × 四态）

| 组 | 用例 | 态 |
|---|---|---|
| C | C-01 Schema 逐字节+SHA / C-02+06 元数据忠实 / C-03 anyOf 空参 4001 / C-04 additionalProperties+七禁剥离 / C-05 pattern 三臂 / EXT-3 七禁快照 / 装配面三键 | **PASS ×7** |
| A | A-01 同用户跨会话 / A-02·KP7 跨用户 4030+never / A-03 跨租户禁部分结果 / A-04 伪造身份剥离 / **A-05 Filter 层无 token fail-closed** | **PASS ×4（A-01~A-04）**；A-05 受控臂=迁移件 PASS（沿袭），HTTP 生产真臂=**NOT RUN**（ACCESS_ENABLED=false + 代际凭据表未建）——四态诚实：受控 PASS≠生产 PASS（R02 口径修正：原文「PASS ×4」未区分 A-05 双臂） |
| Y | Y-01 EMPTY+200 / Y-02 NOT_FOUND 分证 / Y-03 非法 ref 4001 / Y-04 总闸+子闸 / Y-05 重试 attempts+retryCount 忠实 / Y-05b TIMEOUT 不重试 / Y-06 DISABLED / Y-07 脱敏 / Y-08 缺省 / Y-09 敏感零命中 / Y-10 六不写 | **PASS ×11** |
| 矩阵 | T3 72 格逐格重放（真 PermissionScope 代数）+ 执行链 DENY 4030 | **PASS ×2**（mismatch=0，ALLOW=13，跨租户 ALLOW=0） |
| 冒烟 | KP6 三态（未设/false/true 各启一次）+ 端点 200 + 端口清理 | **PASS ×3** |
| 未执行 | 真实模型 L5 选工具链 / pgvector 向量轨 / T4 `query_spare_part` 全链 / 台账建表跨租户端到端 | **NOT RUN ×4**（禁以 mock 或前代数字冒充） |

## 5 测试首跑红灯（如实，含夹具自身错误）

- **run1 编译败**：`ToolAuditRecord` 组件名单数 `attempt()`，用例误写 `attempts()` → 3 处修。
- **run2 全量 224 例：3 Failures / 16 Errors**，逐类根因：
  1. `T3ExecutionTest` **13E**：夹具 `doNothing()` 用在非 void `requireOwnedSession`（返回 `ChatSession`）→ 删 stub，默认 mock 返 null=通过语义；拒绝臂各自 `doThrow`。**夹具自身错误**（生产同型纪律复训）。
  2. `T3ContractTest.patternViolations` **1F**：断言错——`^\d{4}-\d{2}-\d{2}$` 只锁数字形态，"2026-13-99" 合法通过 → 改 "01-13-2026" 真违规，并登记「日历合法性属 schema 外语义、timeFrom 候选态不消费」。**断言自身错误**（非产品缺陷）。
  3. `X6LoopGuardTest` **3E**：主码 `execute` 已 6 参化，stub/verify 仍 5 参 → 4 行 `anyInt()` 适配（合法签名演化，登记 migration-registry §4）。
  4. `Z5.readonlyIdentitySnapshot`：`MaintenanceTicketTool` **javadoc** 含 `FormalTicketPort` 字面命中 C13 tool 包计数 → 改写注释措辞「零建单 Port 触点」（不动断言）。
  5. `PdfTableFixtureTruthTest` **1F**：**骨架继承缺陷**——D48 代际改名时 `FIXTURE-SHA256.txt` 的 fixture-truth 行漏同步（仍钉 D47 值 2c138b6a…），PDF 与 truth json 本体已改名且字节数恒等 → manifest 该行更新为 afc8299e…（复算真值）。
  6. `T3BoundaryTest` 8/8 首跑全绿（无红灯）。
- **P0b 迁移期事故（非测试红灯但须留痕）**：批量替换脚本用嵌套 hashtable+数组，PS 展平致 `$p[0]`=字符串首字符 → `Replace('r','e')` 级联毁损 4 文件；自 D47 源树重拷+管道字面量化恢复。
- run3 **224/224 全绿**；run4 增 2 例后 **226/226 全绿**。

## 6 预算终账

| 资源 | 上限/约定 | 实际 | 判定 |
|---|---|---|---|
| `mvn -o test` | 本文未设硬上限（§7 熔断为「需改 pom/建表/新 errorCode/破契约/需 push」） | **4 次**（KP2 空基线 1 + P4 3 次：编译败/224·3F16E/224 全绿） + P5 加例 1 次 = **5 次** | 全在熔断线内，无触发 |
| `mvn test-compile` | — | 3 次（P0b 1 绿 / P2 1 败 2 编译错 / P2 复跑 0） | — |
| 启动 | 3 次（KP6 三态） | **3 次，全 PASS**（6.094/6.724/6.229 s） | 达标 |
| 远程模型调用 | 0（本轮 NOT RUN） | **0** | 合规 |
| MySQL 连接 | P0 取证 2 次（`MySqlProbe48/48b`） | P5 段 **0** | 合规 |
| PG 连接 | 0 | **0** | 合规 |
| 端口 | 8080 | 三态探测后均已清理（无残留监听） | 达标 |
| pom 改动 | 禁改 | **0** | 达标 |
| `docs\temp_docs\D48\` 删除 | 禁删 | **未删**（含两探测件原样保留） | 达标 |
| push | 禁 | **未 push**（`ahead 7`） | 达标 |

## 7 验证结果三分类

**已执行并通过**
1. `mvn -B -o test` 全量：**226/226，0F/0E/0S，BUILD SUCCESS**（run4，`logs\D48\p4-mvn-test-run4.log`）。
2. 启动冒烟三态 + `GET /api/v1/ai/health`=200（三份日志在 `logs\D48\`；摘要 `probe/kp6-switch-tristate.txt`）。
3. T3 Schema 逐字节+SHA-256 恒等（C-01；`probe/kp3-schema-sha.txt`）。
4. T3 权限矩阵 72 格逐格重放 mismatch=0（`r01\verify\x3-t3-permission-matrix-replay.json`）。
5. 审计五类样例真实落盘（ListAppender 捕获原文，六不写 0 命中；`r01\audit-samples\`）。
6. 串仓禁词 12 token × D48 全产出 0 命中；前代数字未作 D48 断言（H8 自查）。
7. 7 段提交链成形，porcelain=0。

**已执行但失败（已修复后复验通过）**
- run1 编译败、run2 224 例 3F/16E、P2 test-compile 2 错、P0b 替换事故——**均在 §5 留痕并闭环**。

**未执行，建议后续验证**
1. 真实模型 L5 端到端选工具链（`query_maintenance_ticket` 是否被模型正确择用+参数生成质量）。
2. `ACCESS_ENABLED=true` + 代际凭据表落地后的 HTTP 越权端到端 4030 真臂（A-05 生产面）。
3. 工单台账建表与跨会话稳定 ticketRef（§10-1 待授权，属 D49 议题）。
4. T4 `query_spare_part` 全链（本轮零触碰，Schema 亦未迁）。
5. `D48_TOOL_T3_ENABLED=true` 下的真实业务链路联调（本轮仅验证容器可启动+装配在位）。

## 8 提交链（分段，不 push）

| # | hash | 内容 |
|---|---|---|
| 1 | `1268d67` | T3 Schema 迁入 + `ToolDefinitionFactory`（D7/H4） |
| 2 | `d674011` | `ToolRiskMetadata`+`ToolInputValidator`+`ToolContextKeys` 七禁（EXT-3/H2） |
| 3 | `7e14aec` | `MaintenanceTicketTool`+`TicketCandidateStore`+`ToolRegistry`+yml+`DeviceChatService`（D1–D6） |
| 4 | `65d69ca` | `ToolExecutionService` D9 注册表 + D10 子闸 + `RemoteAiChatService` |
| 5 | `2114eb8` | 测试迁移 42 文件（41 件+manifest 修复）+ X6 位型适配 |
| 6 | `ac7055f` | T3 四类测试（30 例 + 72 格重放） |
| 7 | `34b6bb1` | §8 证据件 + 双文档 + D48-03 设计说明 |
| 8 | 本次 | state 文件（本件） |

链根=`71e25cf`（骨架）。远端 `origin/master` 落后 8，**未 push**。

## 9 本轮最重教训（跨轮沉淀）

1. **「任务书预设的现役件能力，落码前必须精读验证」**——本轮三处失准（Y-07 脱敏件无内容 pattern、
   D5 枚举实际无 LOW、D8 ADMIN 清单少列 3 文件）。D47「22 ADMIN 失准」同型复发第 2 次，
   说明**这不是偶发而是任务书编制的系统性风险**：编制者凭记忆/前代口径写预设，执行者若照字面
   实现即产假断言。硬纪律固化为：**凡引用现役件能力或历史数字的断言，先 grep/精读该件，
   再写用例**；失准即登记口径漂移，禁静默适配或造假实现。
2. **「回归绿≠接线绿」第二次应验并闭环**——本轮动了 3 个 `@Component` 构造器，
   226 全绿之外仍强制做启动三态冒烟（D47 DEFECT-1 教训直接生效）。
3. **批量文本替换的结构陷阱**——PS 嵌套数组会被展平，`$p[0]` 退化为字符串首字符，
   造成全文字符级毁损；41 文件迁移事故证明「脚本出事实」的前提是**脚本自身可验证**：
   替换后必须做惯用词完整性抽验，且源树未动是唯一救命前提。
4. **夹具必须生产同型**——`doNothing()` 用在非 void 方法、`FormalTicketPort` 字面量进 javadoc
   撞快照，两者都是「夹具/注释与被测面不同型」导致的红灯，属自伤而非产品缺陷；
   写夹具前先读被测件签名，写注释前先 grep 快照类断言。
