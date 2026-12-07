# D53 迭代状态件（R02 轮 · 增量件）

日期 2026-12-07。本件是 `D53_state_R01.md`（29530/280）的**追加式后继件**，不覆盖前代任何结论；
与前代不同的两处口径（KP49 判据、全量计数 620→621）在 §7 单列更正，其余全为增量。
`iteration_records` 目录原点名件数 1，本件使其增至 2 件（属在册偏差 D98，目录清单已同步说明）。

## 1. 轮次账（R02 轮）

| 轮 | 命令要点 | 结果 |
|---|---|---|
| R26 | 全量连跑复验 | 620/0F/0E/0S · SUCCESS · 52.223s |
| R27 | 全量 + `-Dsurefire.runOrder=random` | 620/**1F** · FAILURE · 51.739s → 抓出 D95 |
| R28 | 单类 FI（D95 修后） | 18/**1F**（FI-18 首跑红） |
| R28d | 单测 FI-18（自记窗口） | 1/**1F** · 取证到 D96（CancellationException / cost=1ms / drain 空队列） |
| R28e | 单测 FI-18（D96 修后） | 1/0F · SUCCESS · **4.176s** |
| R29 | 全量 | 621/0F/0E/0S · SUCCESS · 01:34 |
| R30 | 全量 + random | 621/0F/0E/0S · SUCCESS · 56.293s |
| **R31** | **全量（终态权威）** | **621/0F/0E/0Skipped · BUILD SUCCESS · 01:34** |
| **R32** | **全量 + random（终态权威）** | **621/0F/0E/0Skipped · BUILD SUCCESS · 54.633s** |

## 2. 代码改动（本轮）

| 文件 | 字节/行 | 性质 |
|---|---|---|
| `src\main\java\com\zl\d53\tool\ToolConcurrencyGate.java` | 7110/156 / LF / 无 BOM | main 侧缺陷修复 D95 + D96 |
| `src\test\java\com\zl\d53\tool\D53FaultInjectionTest.java` | 55096/962 / CR=0 / 18 @Test | 新增 FI-18（H48④），兼作 D96 取证载体 |
| `src\main\java\com\zl\d53\tool\ToolExecutionService.java` | 64430/1072 | **本轮未改**（R01 的 H43 五处维持） |

六类合计 167764 3025 行 / CR 合计 0。`git status` 现态：已跟踪改动 3 files（65 insertions / 18 deletions），
未跟踪新增含 `src/test/java/` 整树与 `docs/{evidence,proj_docs,temp_docs}/D53`；**Agent 零 git 写**（HEAD 仍 8bd01a5）。

## 3. 台账与引用

- `docs\evidence\D53\probe\d53-protocol.json` → **8758 / LF / JSON 可解析**；`testTotals` 620/R25 → **621/R31**；
  `canonicalTestLog` → `mvn-test-R31-full-final.log`；新增 `r02Round`（D95/D96 全记录）。历史值 616/620 不回删，仅 `note` 说明。
- 11 处引用点复核：声明 11 / 命中 **11**，全部指向同一件；行号偏差记 D93（任务书 75 → 实测 102）。
- 六件 `schemaSha256`/`schemaBytes` 逐条 `Get-FileHash` 复算：**不等数 0**。

## 4. 编号水位（交下代）

- 偏差：已用至 **D98**（D93 引用行号 / D94 注释指向不存在类 / D95 计数时序 / D96 停机登记时序 / D97 manifest 与本体不自洽 / D98 iteration_records 增件）→ 下代自 **D99** 起。
- 自纠：已用至 **S-69**（S-63 判据版本用错 / S-64 未校验命中数的 Replace 串扰 FI-14 / S-65 源码锚点 `->` 误写 `=>` / S-66 `DEF-*` 命名空间误用于缺陷 / S-67 R01 漏记 diff 第三文件 / S-68 T6 绕闸误判 / S-69 目录计数首轮因参数模式拼路得 0，已复算更正）→ 自 **S-70** 起。
- 禁做：已用至 **DEF-AT**（DEF-AR 禁未校验命中数的同文件多态片段 Replace / DEF-AS 禁凭记忆写源码锚点串 / DEF-AT 禁把 `DEF-*` 用作缺陷编号）→ 自 **DEF-AU** 起。
- 另记参数模式坑：PowerShell 参数模式下 `$ev+'\r01'` 不会做算术拼接，`+` 成字面量 → 路径变 `D53+\r01`；路径一律 `Join-Path`。

## 5. 目录件数（本轮复测现算）

`evidence\D53\r01` = 26 件（含 `verify` 6 / `audit-samples` 24）；`evidence\D53\r02` = 14 件；
`iteration_records` = 2 件；`probe` = 9 件；`cost` = 1 件；
`proj_docs\D53` = 3 件 / 49778B（R02 增补段已追加后的终态）；`logs\D53` = 38 件 `.log`；`temp_docs\D53` = 53 件。
**未删任何件**（含 temp_docs，按用户明令交用户自行决定）。

## 6. 待用户拍板（未决，Agent 不代决）

A-28 是否升为本代即办（D97 已实证后果，建议即办）；DoD-11 下本轮 main 改动（`ToolConcurrencyGate`）的零越界追认；
Q2/Q3/Q5/Q6/Q7；A-24 显式追认；D84 口径；D52 遗留 4 项（列注释 ALTER 是否越权、`ACCESS_ENABLED=true` 部署前置、401/403 折叠 4030、草稿表继承面是否收窄）。

## 7. 与前代口径的两处不同（明示）

1. **KP49**：R01 记 FAIL（清零判据）→ R02 记 **PASS（D83 三态判据）**。R01 件保留不改。
2. **全量口径**：R01 权威 620/R25 → R02 权威 **621/R31**（六类 108→109，FI 17→18）。

## 8. 下代门禁（新增，与 ADR-9 并列）

- **G-1 时序取证面双序复验**：凡以峰值/计数/登记队列为「守卫真生效」证据者，交付前必须另跑 `-Dsurefire.runOrder=random` 并留日志；只跑默认序不判 PASS。
- **G-2 夹具 manifest 与行尾册一致**：受文件级哈希断言覆盖的夹具目录，须同时确认在 `.gitattributes` 的 `-text` 册内；「工作区现态自洽」不得结案（须 fresh-clone 复跑）。
- 上承 ADR-9（改表必做结构对账，用户 2026-12-07 裁决）：ADR-9 管库面，G-2 管夹具面，G-1 管时序面。
