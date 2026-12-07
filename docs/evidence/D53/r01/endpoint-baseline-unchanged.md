# ENDPOINT-BASELINE-UNCHANGED　端点与权限基线未动面

判定：**PASS（未动）**　锁点用例 `RG-09` / `RG-10` / `RG-19`，R18 全绿

本代唯一代码增量在 `ToolExecutionService`（重试判据），按任务书 §5/§8 约束**不得触碰端点面与权限面**。本件以现算计数 + 工作区差异双重证明「未动」。

## 1. 端点计数（方法级映射注解，现算）

| 注解 | 命中 |
|---|---|
| `@GetMapping` | 25 |
| `@PostMapping` | 29 |
| `@PutMapping` | 1 |
| `@DeleteMapping` | 3 |
| `@PatchMapping` | 1 |
| **合计** | **59** |

**口径必须写明，否则跨代不可比**（D51 曾因此误计 80）：

- 类级 `@RequestMapping` **21** 处**不计入**端点数——它们是路由前缀声明，不是端点；
- 「59 + 21 = 80」是旧误计口径，本代与 D52 可比口径均为 **59**；
- 路由前缀实测为 `/api/v1`（`D53` 全仓 20 个控制器皆挂该前缀），故本轮不重复 D52 偏差 D77 的路径口径错。

## 2. 权限守卫计数（同一动作的两种统计面）

| 口径 | 次数 | 文件数 | 说明 |
|---|---|---|---|
| 含定义处 | **16** | **10** | 定义点在 `AccessPolicyService:113` |
| 仅调用点 | **15** | **9** | 去掉定义处自身 |

任务书 §5 写「16 次 / 9 文件」——**混口径**（次数取含定义面、文件数取不含定义面），登记为 **D89**。本代两个口径并列落盘，`RG-10` 断言的是「调用点 15/9 且含定义处 16/10」同时成立，缺一即翻红。

## 3. 工作区差异（`git status --porcelain`，HEAD `8bd01a5`，master，left-right `0 0`）

```
 M D53/D53_TTLAFR/src/main/java/com/zl/d53/tool/ToolExecutionService.java
 M D53/D53_TTLAFR/src/test/resources/d53-table-fixtures/FIXTURE-SHA256.txt
?? D53/D53_TTLAFR/src/test/java/
?? docs/evidence/D53/
```

`git diff --stat`：`2 files changed, 48 insertions(+), 11 deletions(-)`

结论（逐条对得上授权范围）：

1. `src\main\**` 下**只有** `ToolExecutionService.java` 被改——即 A-24 授权的唯一主源码面，`RG-19` 亦以「字节增量 < 6KB 且基线 61,827B」锁死未夹带无关改动（实测 64,430B / +2,603B）；
2. 控制器、`AccessPolicyService`、权限矩阵、`ToolOutcome`、错误码枚举、6 份 `*.schema.json`、`ToolDefinitionFactory.java` **零写入**；
3. `FIXTURE-SHA256.txt` 改 1 行是本代夹具台账自洽所需（迁移件计数对齐），非 SQL 内容改动；
4. 未跟踪面全在 `src\test\java\`（75 件）与 `docs\evidence\D53\`，属本轮授权的测试与证据产出目录；
5. Agent 零 git 写：无 commit、无 push，`left-right 0 0` 未变（A-29 执行）。

## 4. 行尾保护实测（修正任务书 H51 的隐含前提，A-28 现状取证）

**先纠仓库根口径**：git 根是 `E:\AI\project\AI-Learning-one\M4-Java`（**不是** `D53`），`.gitattributes` 位于该根且被 git 跟踪（`git ls-files .gitattributes` = **1** 件）。首版本件曾写「仓库根无 `.gitattributes`」——那是把 `D53\` 当成根去查的**假结论**，已按实测更正（自纠见状态件 §9）。

`git check-attr text` 逐件现测（非按目录推断）：

| 对象 | `text` 生效值 | 结论 |
|---|---|---|
| `D53\...\tools\query_spare_stock.schema.json` | `unset` | `-text` 生效 |
| `D53\...\tools\create_ticket_draft.schema.json` | `unset` | 同上 |
| `D49\...\tools\query_spare_stock.schema.json` | `unset` | 同上（全仓规则 `*.schema.json -text`） |
| `D53\...\d53-table-fixtures\*` | **`unspecified`** | **未授 `-text`**，随 `core.autocrlf=true` 归一 |

故任务书 H51 括注「`.gitattributes` 已全局 `*.schema.json -text`」**为真**；但该句隐含「冻结面已受行尾保护」**不完整**——`FIXTURE-SHA256.txt` 所在的**夹具目录**没有被覆盖。逐代现测：

| 代际 | 夹具目录 `text` | `FIXTURE-SHA256.txt` 工作区行尾 |
|---|---|---|
| D45 / D48 / D49 | `unspecified` | CRLF ×10 |
| D46 / D47 | `unset`（已授） | CRLF ×10 |
| D50 | `unset`（`.gitattributes` 内 D50 DEF-D 补录） | **LF** |
| **D51 / D52 / D53** | **`unspecified`（缺条目）** | **LF** |

`D53\...\src\test\resources\d53-table-fixtures\` 实测 **11 件**：7 个 PDF（二进制，CR/LF 天然混布——例 `d53-fault-code.pdf` 15,563B / CR=78 / LF=143，正是 `RG-12` 首跑 `MalformedInputException: Input length = 4` 的来源）+ 4 件纯 LF 文本（`d53-pipe-continuation.md` 280B、`d53-pipe-table.md` 289B、`FIXTURE-SHA256.txt` 870B、`fixture-truth.json` 11,798B）。

风险实证——`git diff` 对本代两个改动文件直接打出：

```
warning: in the working copy of '...ToolExecutionService.java', LF will be replaced by CRLF the next time Git touches it
warning: in the working copy of '...FIXTURE-SHA256.txt', LF will be replaced by CRLF the next time Git touches it
```

`core.autocrlf` 实测 = **true**。后果：本机哈希全绿，但**他人 fresh checkout 会把工作区 LF 刷成 CRLF**，使 `FIXTURE-SHA256.txt` 的文件级哈希与 `RG-11` 字节锁在别的机器上漂移。`.gitattributes` 内 D50 的补录原文已承认「首版只登记了 D46/D47 两代」并只补了 D50 自身——**D51/D52/D53 三代至今仍缺条目**。

处置：任务书 **A-28**（追加 `D53/D53_TTLAFR/src/test/resources/d53-table-fixtures/** -text`）属 L1 边缘——改的是**仓库级共享配置**，且若一并补 D51/D52 会触及相关代际条目，**本代未擅动**，仅落此证据待裁决。补充事实：`-text` 只改变此后 add/checkout 的归一行为，**不改写已在 blob 中的内容**。

## 5. 指针

用例 `RG-09 / RG-10 / RG-11 / RG-12 / RG-19`、`FI-13`；`probe\kp46-namespace-scope.md`、`r01\verify\frozen-hashes.json`；仓根 `.gitattributes`（含 D50 DEF-D 补录原文）；命令留痕 `docs\temp_docs\D53\D53-evidence-mechanical-R03.ps1`。
