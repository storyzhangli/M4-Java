# D50_state_R01 — 代际状态件

| 项 | 值 |
|---|---|
| 代际 / 轮次 | D50 / R01 |
| 主题 | 工具 Schema 与输入防御 |
| 模块 / 包 | `D50/D50_TSAID` / `com.zl.d50` |
| 任务书 | `docs\temp_docs\D50\D50-项目迭代任务书Prompt-工具 Schema 与输入防御.md`（459 行 / 46,577B，R2.1 定稿） |
| 扫描留痕 | `docs\temp_docs\D50\D50-taskbook-scan-facts.md`（539 行 / 32,546B） |
| 开工 HEAD | `6bca206`（porcelain 0）→ 用户 17:09 提交 `e8f87e3`「D50 项目迭代」（98 files / 22901 ins / 202 del）→ 当前 HEAD `e8f87e3`；两轮均**零 git 写**（本方无 commit） |
| 状态 | R01 主体改造完成，3 处硬红灯待拍板（§5） |

## 1 测试基线演进（口径：`mvn -o -B -f D50\pom.xml -pl D50_TSAID test`，实跑，非推算）

| 阶段 | Tests | 通过 | 失败 | Errors | 说明 |
|---|---|---|---|---|---|
| 迁移后首基线 B（改造前） | 265 | 262 | 3 | 0 | D49 51 件定向迁移后实跑；此即 KP18 要求的「先于改造留存」对照物 |
| H17/H18 改造后（本轮当前） | 280 | 277 | 3 | 0 | 新增 `D50ConcurrencyAndChainGuardTest` 15 件全绿；3 处失败与 B 同集合，**零回归** |

B 的 3 处失败集合（三处均可归因骨架提交，非本轮引入）：

1. `PdfTableFixtureTruthTest:264` — 夹具 manifest 锚失配
2. `D50ContractTest:45` — T5 Schema 锚漂移的活断言后果
3. `D50NegativeGateTest:154` — `ToolNames.java` 注释被删空的活断言后果

## 2 P0 门禁结果（严格三态，不互洗）

| KP | 内容 | 结果 | 证据件 |
|---|---|---|---|
| KP12 | 改 pom 前 dependency:tree | PASS | `r01\dep-tree-before.txt` 1,563B/22行 |
| KP13 | 无界执行器取证（32 路 A/B 实测） | PASS（证实 D17） | `probe\kp13-concurrency-probe.txt` 1,514B |
| KP14 | 工具数据路实证（需启动 + PG） | **NOT RUN** | 见 §6，不得记为通过 |
| KP15 | 链级预算可达性复算 | PASS（原式已废） | 本件 §4 |
| KP16 | 5 件 Schema 现算 SHA + 建 `d50-protocol.json` | **FAIL（红灯）** | `probe\kp16-schema-sha.txt` 513B + `probe\d50-protocol.json` 3,516B |
| KP17 | `help:effective-pom` 实测 `parameters` | PASS（推翻注释） | `probe\kp17-effective-pom.txt` 428,374B |
| KP18 | 改造前冻结等价基线 | PASS | `logs\D50\mvn-test-R01-baseline2.log` B=262/265 |
| KP19 | 改 pom 后 dependency:tree + Schema 字节未变 | PASS | `probe\kp12-kp19-dep-tree-diff.txt` 1,247B |
| KP20 | 悬空引用整册清点 | **FAIL（范围大于 D28 记载）** | `r01\dangling-refs.md` |

## 3 本轮改动清单

授权内（L2 需求驱动 / 已留痕）：

- `D50\pom.xml` — 121→135 行，新增 property + dependencyManagement 条目（A7/H20）
- `tool\ToolConcurrencyGate.java` — 新建（H17）；含自审修正的许可泄漏缺陷
- `config\ToolGuardConfigurer.java` — 新建，配置注入桥（不改既有构造器族以护 H21）
- `tool\ToolExecutionService.java` — 统一超限裁决面、`deadlineOf()` 收敛 5 处内联三元式、`chainRemainingMs()`、`applyGuardConfig()`、`chainWallBudgetMs()`、`shutdown()` 走闸 `close()`
- `tool\ToolContextKeys.java` — 新增 `TOOL_CTX_CHAIN_DEADLINE_MS`
- `service\RemoteAiChatService.java` — 链级墙钟写入方接线（`chainContext()` 副本下传，缺省不写键=行为恒等）
- `resources\application.yml` — `app.tool.concurrency.max-inflight` 与 `app.tool.chain.max-wall-ms` 两键
- `tool\ToolDefinitionFactory.java` / `tool\ToolNames.java` — D27 空格笔误 7 处（行数不变 165/44）
- `src\test\...\D50ConcurrencyAndChainGuardTest.java` — 新建，15 件
- `src\test\java\**` — 51 件 D49→D50 定向迁移（脚本 `temp_docs\D50\d50_migrate-tests.ps1`，幂等）

## 4 预算两闸复算（KP15，替换已失效的 `Σ全工具` 口径）

```
单回合可达最坏 = 30000(模型轮) + 3x8000(T2/T3/T4 同族上限 3) + 1x5000 = 59000 ms <= 60000 ms  余量 1000
链级工具墙钟上限 = 60000 - 30000 = 30000 可用，取可达最坏 29000 ms（保守留 1000 观测余量）
```

旧口径 `Σ全工具=64000 > 60000` **已作废**：该式隐含「工具数 <= perTurn 且各取最大」，
但 R2 族同轮上限 3 使 5 工具同时取最大不可达，故 64000 不是可达组合，不能用作否决新工具的依据。

## 5 待拍板（三项 L1 硬熔断，我未擅自处置）

**P-1 T5 冻结 Schema 被骨架改掉**（`D78D384D`/1310B → 实测 `FF26FBF2`/1306B）

- A 回灌 D49 原文（属 §6 A8 明令禁改件，需解除该禁令）
- B 承认现状，改注释锚与 `D50ContractTest:45` 为实测值
- C 回灌并另立例外说明件

**P-2 `FIXTURE-SHA256.txt` 的 `fixture-truth.json` 行锚失配**（`cd1306e6` → 真值 `d967c36b`）

- A 仅重登记该行（夹具本体不动，9 个 PDF/MD 已实测 D49↔D50 逐字节恒等）
- B 回退 `fixture-truth.json` 使旧锚成立（会撤销 `6bca206` 的空格修复且代际字样倒退）
- C 改断言为运行时重算（永久失去夹具篡改检测，不建议）

**P-3 `ToolNames.java` 注释被删空致 `D50NegativeGateTest:154` 红**

- A 补回 `D49` 字样（与 D25「禁擅补」冲突，需明令解除）
- B 把 Y-04 断言改为代际无关形态
- C 仅清空格不补字样（红灯保留）

## 6 未执行项（NOT RUN，不得计为通过）

- KP14 工具数据路实证：需 `D50_TOOL_KB_SOURCE=rag_vector_store` + `ACCESS_ENABLED=true` 实启动并读
  `Environment` 实际值，依赖 PG 可达；本轮未启动应用，故**未取证**。
- H15（`ToolInputValidator` 5 volatile + 5 懒加载收为不可变登记表 + 唯一 `validate(String,String)`）未动。
- H16（`tool\meta\ToolDescriptor` record，`ToolNames`/`ToolDefinitionFactory`/`ToolRegistry` 三处同源）未动。
- ~~技术文档与质量报告尚未产出~~ **已失效，本件定稿时两项已交付**，见 §8 交付台账。

## 7 新增偏差登记（追加，不改写 D1–D28 原文）

| 编号 | 内容 | 定性 |
|---|---|---|
| **D29** | 任务书 §8.3 表定「调用次数超限→`DENIED`」与 H21 锁定冲突：`T3BoundaryTest:98` 断言 5002、`X5ExecutionFailureTest:169` 断言 BACKEND_FAIL。我按 §8.3 落地后**实测转红 2 件**，已回正为 BACKEND_FAIL/5002。收敛只做结构单一化，不改终态语义。 | 任务书缺陷（须修订 §8.3） |
| **D30** | D28 悬空引用口径不足：实测 **17 处**引用片段（D28 记 6+3=9），因 D28 只扫 main+config 未扫 test 树。分类：EXISTS 5 / NEVER_CREATED 8 / **CROSS_REPO 4**。CROSS_REPO 指向 `docs/evidence/D41/**`，而本仓 `docs\evidence` 仅有 D45–D50，D41 属 M3 仓——**跨仓引用**。 | 台账缺口扩大 + 新增跨仓违规 |
| **D31** | 任务书 §0.4 注释锚归属错记：`82EAC28F` 实属 **T3 `query_maintenance_ticket`**（`ToolDefinitionFactory.java:79`），非 `search_fault_manual`；后者（T2）无注释锚，实测 `FD51CB5A`。 | 任务书事实错误（已按实测建件） |
| **D32** | KP17 实测 `<parameters>true</parameters>` 在册 → `ToolRegistry` 注释「本仓 pom 无 -parameters」不成立（D24 假设证实）。装配路径按 KP17 明令**未动**。 | 注释与事实冲突 |

## 8 R01 交付台账（本件定稿补记，字节数均经 `[IO.File]::ReadAllBytes` 回读）

> **[本节字节/行数已被 §11 取代]** 下列数值采集于交付件 EOL 归一之前，且当时依据的"本仓 md 全 CRLF"前提已被 §11 S-1 实测推翻。终值以 §11 表为准，本行仅作历史留痕。

| 件 | 路径 | 字节 | 形态 |
|---|---|---|---|
| 技术文档 | **已按 §9.1 精确件名回正**：原名 `D50-01_工具并发有界闸与链级墙钟预算实践.md` 改名为 `D50-02_工具Schema与输入防御_说明与操作实践指南.md`，另新建 `D50-01_工具Schema统一与输入防御_全量信息与操作.md`（改名前该件记 13,246B） |
| 质量报告 | `docs\evidence\D50\r01\quality-report.md` | 4,167 | 44 行 / 无BOM / 全CRLF |
| 状态件（本件） | `docs\evidence\D50\iteration_records\D50_state_R01.md` | — | 无BOM / 全CRLF |
| 成本账 | `docs\evidence\D50\cost\r01-cost-ledger.jsonl` | 5,094 | 20 行 / 每行可 `ConvertFrom-Json` / 与实件字节核对失配 0 |
| 协议登记（D23） | `docs\evidence\D50\probe\d50-protocol.json` | 3,516 | KP16 现算值，非手抄注释 |
| 悬空台账（KP20） dangling-refs.md` | 5,183 | 21 引用 / 7 存在 / 8 从未建件 / 6 跨仓 |
| 端点台账（补 D49 缺件） | `docs\evidence\D50\r01\endpoint-inventory.tsv` + `-summary.txt` | 8,878 + 2,590 | 57 方法级 / 20 类级 |
| 无界取证（KP13） | `docs\evidence\D50\probe\kp13-concurrency-probe.txt` | 1,514 | 32 路 A/B 两轮 |
| 依赖对照（KP12/19） | `docs\evidence\D50\probe\kp12-kp19-dep-tree-diff.txt` | 1,919 | 归一化差异 0 |

### 未交付（R01 范围外，如实登记）

- H15 / H16 代码改造与 §9 要求的其余新增测试（本轮交付 15 件，任务书目标 >= 56 件）。
- KP14 数据路实证留痕。

## 9 本会话自纠（追加）

| 编号 | 事实 | 定性 |
|---|---|---|
| **D33** | 上一问交付的 `ONE线仓库全景摘要.md` 实际落点为 `docs\temp_docs\Dnn\ONE线仓库全景摘要.md`（28,280B / 319 行 / 无BOM / 全CRLF / 10 节完整），**并非我当时所述的 `docs\` 根**。该目录被 `.gitignore:40 /docs/temp_docs/` 整目录忽略，故我先前"非 temp_docs、可入库"的判断**两项均不成立**。文件内容与 present_files 交付本身有效，错的只是位置与入库性描述。 | 我的陈述错误（位置 + 入库性） |
| **D34** | 同上暴露 `docs\temp_docs\Dnn\` 为**占位名目录**（`Dnn` 未替换成真实代际号即落盘），目录内 2 件。属命名缺陷。 | 命名缺陷 |
| **D35** | `logs\D50\mvn-compile-R01.log` 此前被记为"已落件"，实测**不存在**：那次 `mvn -q test-compile` 零输出，`Tee-Object` 收到空管道不建文件。编译留痕由后续 test 运行蕴含（280 tests 可运行即已编译）。 | 记录与实际不符（已作废该条） |
| ~~**D36**~~ | **[本条已于 2026-12-03 撤回]** 原记 `docs\proj_docs\D50\D50-01_*.md` 首次经 Write 落盘产生 175 个裸 LF，与"本仓 md 全 CRLF 惯例"不符，已归一为 CRLF。 | **前提为伪**：实测主源码 java、`application.yml`、`docs\proj_docs\**` 与 `docs\evidence\**` 全部前代 md 均为 LF（`D48-02` LF=123、`D49-01` LF=46、`D49 quality-report` LF=50、`D45 milestone-report` LF=78），`pom.xml` 为 CRLF，唯一 CRLF 件是用户自己的 `D50-知识笔记-*.md`（2619 处）。我当时把自己上一轮产物恰好是 CRLF 当作仓库惯例，据此主动把符合惯例的 LF 改成 CRLF，属**引入偏差**而非纠正偏差；原引的前代 CRLF 计数无法复核，不予采信。处置见 §10.3 S-1：本轮 10 件自撰交付件已反向归一为 LF。 |

---

## 10 缺陷扫描与整改（第二段交付）

扫描面：重复字面量与同源副本、跨仓与悬空引用、`.gitattributes` 覆盖、注释与代码一致性、取证脚本可靠性。

### 10.1 五类缺陷与处置

| 编号 | 缺陷定性 | 实测依据 | 处置与边界 |
|---|---|---|---|
| DEF-A | 链级墙钟预算 29000 是 catalog deadline 的第四处手写副本 | `ToolRiskMetadata` deadline 实值 T1=5000/T2=5000/T3=8000/T4=8000/T5=8000；原式 `3L*8000L+5000L` 同值另写 | 改为 `T2+T3+T4+T5` 求和推导，取值恒等，H21 不破。副作用：该字段不再是编译期常量，决定 DEF-B 的 max-wall-ms 不能内嵌注解 |
| DEF-B | 注解串内藏独立数字副本，与自身 javadoc"不定义业务数字"矛盾 | `:4` 与 `:29000` 均在注解内 | max-inflight 内嵌 `MAX_TOOL_CALLS_PER_TURN`；max-wall-ms 去注解默认值，由 yml 单一供给、缺键 fail-fast |
| DEF-C | 错误码/文案/回包串各 5 份字面量副本，文案与 `ResultCode#SYSTEM_ERROR.msg` 逐字重复却零 import | 1009 行内 `"5000"`×5、同文案×5、同回包串×5；`ResultCode` 实在 `com.zl.d50.common` 且用 Lombok `@Getter`，访问器为 `getMsg()` | 收敛为三 private 常量；不引入跨包 import，一致性由测试 D-13 机器锁定。守卫拦下第 6 处命中，来自我新写的 javadoc，删注释内分号后通过 |
| DEF-D | `.gitattributes` 自述规则 ② 应覆盖表格夹具目录，实际漏列四代 | 首版仅 D46/D47；`git check-attr text` 实测各代 `unspecified`；四代 `FIXTURE-SHA256.txt` 工作区均为 CRLF 而 blob 为 LF | 仅授本代 D50 并把该 manifest 归一为 LF，使工作区字节等于 blob 字节，diff 由整文件 10 行收敛到 1 行。D45/D48/D49 不代处：同授会使三份前代 manifest 各多 10 行 diff，且未来 add 会把 CRLF 写进前代 blob，越 L1 动前代冻结件边界 |
| DEF-E | 跨仓引用未标属主，且含一条三重路径错误 | 见 §10.2 | 分类处置 |

### 10.2 跨仓引用：实测细分三类并推翻首轮分类

`M3-Java\docs\evidence` 实测含 D25–D44，故 D41 确属 M3-Java 仓（推断升级为实测）。逐路径核验后：

| 类别 | 事实 | 处置 |
|---|---|---|
| 有效跨仓引用（未标属主） | `M3-Java/docs/evidence/D41/R01/` 与 `D41/R01/tests/` 真实存在 | 注记补明属主，不判悬空 |
| 三重路径错误 | `M3-Java/docs/evidence/D41` 下无 `repair` 子目录（顶层 17 项枚举实测）；全仓 `*atomic-claim-realdb*` 唯一命中为 `D40/repair/D40-R02-…json`。该注记三错叠加：代目录错（D41 应为 D40）、文件名错（d49-R02 应为 D40-R02）、我 D49→D50 迁移时又把 `d49-` 机械改成 `d50-`（而 D50 KP14 为 NOT RUN，本仓不存在任何 d50 命名 realdb 件） | 改写为"三处均为路径与注记错误，非数据丢失"的定性表述，不复述不可解析路径字面量 |
| 生成器注记逐代失真 | `fixture-truth.json.source` 自 D48 起逐代复制写 `D47TableFixtureGenerator`；该类全仓零实体（D45 探针 `kp1-baseline-verify.md:62` 早记缺 `D44TableFixtureGenerator.java`），与同目录 manifest 自称的 `D50TableFixtureGen` 互相矛盾 | 仅改本代件并补双名溯源；D48/D49 属前代文件，列建议待授权 |

### 10.3 自纠（S 系列）

- **S-1（推翻上一版记录）** "本仓 md 全 CRLF 惯例"前提为伪，据此登记的 D36 属虚假自纠条目，已撤回；10 件自撰交付件反向归一为 LF。可辩护口径是**对齐同目录前代件**，不是全仓统一。
- **S-2** `*.schema.json -text` 是无前缀全局模式，已覆盖各代 tools 目录；我曾判其缺覆盖，属把 glob 语义读错。§9 D35 的"扫描漏扫多形态"归因随之修正。
- **S-5** 锚点批量替换吞 import：`.Contains` 只校验命中数、未校验替换后内容，吃掉原有 `import java.util.List;`；对照 `git show HEAD:...` 确认 HEAD 有、现无，是我的副作用。教训：替换后必须校验目标行存在性。
- **S-6** 首版守卫测试假绿四处：`D-07` 只比生效值与描述符键（两串本来相同，抓不到漏改注入点）；过滤条件找小写 `enabled` 而常量后源码只剩大写 `ENABLED_KEY`；`application.yml` 为嵌套树形使 `contains("app.tool.t3.enabled")` 恒假，改零依赖缩进栈展平；`ToolNames.all()` 不存在，改用测试侧独立列举 `ALL_TOOL_NAMES`。修正后 30/30 通过。
- **S-7** 跨仓引用注记两处校正：① `D49`→`前代` 批量替换破坏"前代实证"等复合词产生"前代代"，二次校正；② **本条前版陈述"已改写为不复述不可解析路径"与实测不符，现予更正**——重扫显示 `DocumentSyncServiceAtomicClaimTest` L36/L39 的 `{@code}` 内仍保留历史错误路径字面量（作为"三错形态"的取证记录），另 4 处 `docs/evidence/D41/...` 均已带"同级 M3-Java 仓"属主。L36 唯一残余瑕疵是路径混用反斜杠（`D41\repair`）构成自身不可解析形态，已归一为正斜杠并就地补注属主。判据修正为：**带属主标注的历史形态留痕不属跨仓禁词，无标注的裸路径才是**；据此前版的绝对化表述撤回。
- **S-8** PowerShell 变量名大小写不敏感连犯三次（`$M`/`$m`、`$T`/`$t`），致路径被 hashtable 与 `"Total time"` 串覆盖。
- **S-9（本轮新增）** 本件更新脚本的 here-string 结束符 `'@` 未顶格，PowerShell 静默把后续内容并入字符串（语法检查仍判 OK），导致首次运行两处替换与追加全部未生效。同时两处锚点文本系凭记忆书写，与真实文件不符（真实为 `## 8 R01 交付台账（…）`、`| **D36** |`）。改用正则定位行索引后成功。教训延续 S-3/S-5：改文件前必须回读锚点原文。
- **不是缺陷的判定** `Z5InjectionDefenseTest:134` 断言 FormalTicketPort 引用面 9 处，实测 10 行——含 `FormalTicketPort.java:13` 接口声明本身，排除即 9，`tool` 包命中 0 亦真。口径成立，记为注记问题，不改代码。

### 10.4 状态件自身写入过程的两处自纠

- **S-10（同一缺陷当场复发）** 本件 §10.3 S-1 刚记下"要对齐同目录前代件的 LF"，紧接着用
  `[IO.File]::WriteAllLines` 写本件——该 API 取 `Environment.NewLine`，Windows 下为 CRLF，
  于是全文 182 行**又变回 CRLF**。已改 `[IO.File]::WriteAllText` + 显式 `\n` 归一。
  根因不是不知道结论，是**写完没回读 EOL 就宣称完成**；结论落纸与执行落地之间缺一道自检。
- **S-11（编号断档）** 追加时从 §9 直接跳到 §11，§10 空缺，交叉引用随之错位。已重编为
  §10 缺陷扫描与整改、§11 终局验证，并同步修正正文 5 处交叉引用。

## 11 终局验证（第三段交付）

| 项 | 终值 | 口径 |
|---|---|---|
| 全量测试 | 310 / 0 / 0（本表原记，**已被 §12 的 322 取代**） | `mvn-test-R01-final-close.log`，Total time 29.100 s |
| 测试链演进 | 262 → 280 → 306 → 310 | 四阶段各留日志，中间 BUILD FAILURE 态未计通过 |
| 测试类 / 支撑类 | 52 / 1（合计 53 个 java 文件） | 递归计数 |
| 本轮新增用例 | +45 = 15（并发与链级）+ 30（Schema 与描述符） | `@Test` 计数；任务书 §9 目标 ≥56，**差 11 件，FAIL 如实登记** |
| Maven 执行次数 / 累计耗时 | 18 次 / 569.933 s | `logs\D50\*.log` 计数与 `Total time` 正则求和 |
| 工作区 diff | 15 files / 404 ins / 202 del（**已随 `e8f87e3` 入库**；自检轮工作区另 5 files / 121 ins / 411 del） | `git diff --shortstat` |
| git 写操作 | 0 | 未 add、未 commit、未 push |
| 交付件 EOL | 全部 LF / 无 BOM | 对齐同目录前代件；`pom.xml` 保持 CRLF 未动 |
| 悬空引用 | 0 | 本轮新造的 `t5-schema-drift.md` 引用已落盘（3355B / 46 行 / LF） |
| 三处历史红项 | P-1 / P-2 / P-3 全部结案转绿 | 见 quality-report.md V-3/V-4/V-5 |



## 12 自检追加轮（第四段交付，18:08）

触发为用户指令"自检 D50 迭代是否遗漏技术文档"。**结论：不仅遗漏技术文档，§9.1/§9.2/§11.3 逐条
实测后暴露 6 组硬缺口**，本代"门禁 PASS / 交付齐套"的表述因此作废并已更正（详见
`r01\quality-report.md` §8–§11）。

### 12.1 缺口与终态

| 项 | 自检前 | 自检后 |
|---|---|---|
| §9.1 技术文档 | 1 件且件名/定位皆不符 | **2 件精确件名**：`D50-01_…_全量信息与操作.md`（23,720B / 349 行）、`D50-02_…_说明与操作实践指南.md`（23,650B / 381 行）；均 LF / 无 BOM |
| §9.2 证据件 | 26 件，缺 13 件 + `audit-samples` 合件 | **40 件**（r01 29 / probe 7 / chain 1 / audit-samples 1 / cost 1 / iteration_records 1） |
| DoD 第 3 款 | 310 < 321 **FAIL** | **322 PASS**（新增 `D50ConvergenceGuardTest` 12 件） |
| DoD 第 4 款 | `catch(TimeoutException)`=5、三元式=2、TIMEOUT 串=5 **FAIL** | **1 / 1 / 1**，`volatile Schema`=0 → **PASS** |
| §9.3 成本账 | 61 行合六字段者 **0 行** | 纯追加 **16 行**全合规（`git diff` **16 增 0 删**；旧 61 行逐行原样） |
| `audit-samples` | 拆成 5 分件（L368 禁止的漂移） | D50 级合件（5 行逐字合并），分件与 `index.json` 保留 |
| `ToolExecutionService` | 1018 行 | **946 行 / 55,968B**（净减 72 行） |

### 12.2 一处**行为变更**（非纯收敛，必须单列）

`runGuarded` 新增 `catch (ToolConcurrencyGate.ToolRejectedException)` 显式分支映射
`DENIED` + `denyCode` + `CONCURRENCY_GUARD`。原实现无该分支，竞态拒绝会落
`catch (Exception)` → `BACKEND_FAIL/5000`，与 §8.3 及既有测试
`D50ConcurrencyAndChainGuardTest`（"并发超限落 DENIED，H19 禁造新码"）不一致。
判定为契约对齐而非扩语义；终态 322 全绿证明无用例依赖旧形态。

### 12.3 新缺陷两项（登记未改）

- **DEF-G**：`D50ContractConsumptionTest` 于测试期回写 `r01/timeout-recheck.json` 与
  `r01/verify/c04-schema-equality.json`，Map 键序不定 → 已提交证据件假性变更（**取值不变**）。
- **DEF-H**：`app.tool.t3.enabled` 取 `${D50_TOOL_T3_ENABLED:false}` 带代际号，违反同文件
  L266「键名按 H12 不带代际号」自述，且与 `TOOL_T4/T5_ENABLED` 形态不一致；按
  `TOOL_T3_ENABLED=true` 注入静默无效。属外部接口 + 跨代资产（L1），待授权。

### 12.4 本轮自纠（追加，不改写 S 系列原文）

| 编号 | 事故 | 根因 | 拦截方式 |
|---|---|---|---|
| S-12 | 新常量插入致 **BUILD FAILURE** | 锚点 `BACKEND_FAIL_PAYLOAD =` 是**跨行声明**，插在了等号与初始化式之间 | 编译失败即定位，移尾修复 |
| S-13 | 2 件守卫测试失败，**险些误报主源码缺陷** | ①剥反斜杠后 `"([^"]*)"` 只截到 `{`；②`^\s*` 中 `\s` **吞换行**使方法体切片退化为 1 行 | 改为整行判定 + 起点取 `private` 偏移；PS 镜像复算后再花 mvn 配额 |
| S-14 | 证据件落出**空表**（以格式冒充内容） | 日志正则 5 组结构误取 `Groups[6]` 得 `$null` | 回读发现，重写为 17 类 / 102 件并把筛选口径写入正文 |
| S-15 | `$L`（List）被 `foreach($l in …)` 覆盖成 String，6 锚点全 0 命中 | **PowerShell 变量名大小写不敏感**——同类坑第 4 次复现（前有 `$M/$m`、`$T/$t`） | 脚本在写盘前报错，文件未损（回读 13,957B/115 行确认），改名 `$gl` 后 6/6 命中 |
| S-16 | 险些按 D49 五段式写 §9.1 文档骨架 | 未回读任务书即动手 | 重读 L346 发现 8 段骨架要求，按原文全覆盖并逐标题正则核验 8/8 |

### 12.5 预算与终态指针

- `mvn test` 全量 **18 次** > 告警线 14 → 登记 `over-budget-continue`（L250：超限不停工）。
- 终版测试指针：**`logs/D50/mvn-test-DoD4-final2.log` → 322 / 0 Failures / 0 Errors / BUILD SUCCESS / 33.732 s**。
  本件 §11 所记 310 为收敛前轮次，仍真实但已非终态。
- `logs/D50/*.log` 共 **23 件**，`Total time` 累计 **751.381 s**。
- 启动冒烟 **0 次**、MySQL/PG 建表 **0/0**、`git` 写 **0 次**——均未越 L1。

### 12.6 记忆口径更新点

1. **技术文档属 DoD 第 6 款硬指标，不是收尾装饰**：§9.1 件名是任务书精确指定的，"写了 1 篇相近主题"等于没写。
2. **"交付齐套"必须以 §9.1/§9.2 字面核对为判据**，不得由自我声明得出。
3. **扫描器自身会造错**：同族错误三次（枚举漏末位、懒配符截断、捕获组索引）；落件前须换独立方法复核。
4. **`NOT RUN` 不是合法终态（H14）**：做不到就给"已证层级 + 阻塞点 + 处置选项"。


### 12.7 核验标准自身的一处过宽判定（DEF-I，登记为口径而非缺陷）

终检脚本按「交付件应全 LF」扫 `docs/evidence/D50/**` 的 `.md/.jsonl/.txt/.csv/.json`，
报出 **11 处 CRLF**。逐件复核后判定：**文件没错，是我的判据错**。

证据（前代同类件实测，同一相对路径）：

| 件 | D48 | D49 | D50（本轮） | 生成方式 |
|---|---|---|---|---|
| `r01/timeout-recheck.json` | **15 CRLF** | — | **15 CRLF** | 测试内 Jackson 输出（平台默认换行） |
| `probe/kp*-*.txt` 类 | `kp2` 41 CRLF、`kp3` 1 CRLF、`kp4` 8 CRLF | `kp3-kp4` 1 CRLF | `kp16` 5、`kp17` 11641、`dep-tree-*` 各 22 | PowerShell `Out-File` |
| `r01/freeze-verify.json` 类 | — | — | `verify/c04-schema-equality.json` 5 CRLF | 测试内输出 |
| `r01/*.jsonl` 审计分件 | 1 CRLF | `chain-model-tool-events.jsonl` **0 CRLF** | 5 分件各 1 CRLF | 测试内输出 |

**回正后的口径**（替代"交付件全 LF"这一过宽断言）：

1. **自撰件**（我手写正文的 md / 合并生成的 jsonl）→ **LF**，本轮 14 件 CRLF 合计 **0** ✓；
2. **工具/测试原样生成件** → 随其平台默认（多为 CRLF），**不得为凑 LF 而改写**，
   否则证据不再是被捕获的原始输出，属**伪造留痕**；
3. 与前代同路径件**逐件对齐**即合规：`timeout-recheck.json` D48=15 CRLF 与 D50=15 CRLF 同型 ✓；
4. 已识别的一处内部不一致（保留并说明，不改）：`audit-samples\d50-tool-call-samples.jsonl`
   合件为 LF，而其 5 个来源分件为 CRLF——合件是我按行 `Trim()` 后以 `` `n `` 拼接的派生件，
   行内容与分件逐字相同，仅行尾取派生件口径（LF）。

方法论留痕：**"零残留"类断言必须先定义判据作用域**。把"手撰件口径"套到"生成件"上，
会同时制造虚假缺陷与掩盖真实缺陷（本轮真实缺陷是 DEF-G 的键序回写，而非行尾）。
