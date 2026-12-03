# D50 R01 质量报告 · 工具 Schema 与输入防御

生成时间：2026-12-03 15:04（Asia/Shanghai）；**§8 起为 18:08 自检追加轮**，同刻 `get_current_time` 复核
仓库：`E:\AI\project\AI-Learning-one\M4-Java`　分支 master　开工 HEAD `6bca206` → **当前 HEAD `e8f87e3`**（用户 17:09 提交「D50 项目迭代」98 files / 22901 ins / 202 del）；两轮均**零 git 写**
作用域：`D50/D50_TSAID`（包 `com.zl.d50`）
本报告为本轮**终版**，取代此前中间版；前版所述测试数与自纠结论已按实测更正（见 §6）。

## 1 结论

~~**迭代完成，缺陷扫描与整改完成，门禁 PASS。**~~ **本结论已被 §8 自检轮推翻，此处保留原文不删（证据只追加），终版结论见 §9。** 原句依据是"H15–H22 已落地 + 310 全绿"，但**未对任务书 §9.1/§9.2/§11.3 逐款量化实测**：自检当场暴露 6 组硬缺口（§8.1），其中 DoD 第 3/4/5/6 款实为 FAIL。整改后终态 **322 tests / 0 Failures / 0 Errors / BUILD SUCCESS**，历史三处红项 P-1/P-2/P-3 仍为绿。

未闭环项 2 类，均为**外部前置**而非本轮可解：H22 运行时数据路实证需真实 PG18 实例（含一次获批建表），真启动接线验证需项目首个 `@SpringBootTest`（受 pom 熔断与夹具成本约束）。

## 2 实际扫描发现（数字现算）

### 2.1 资产与规模

| 项 | 实测值 | 口径 |
|---|---|---|
| 本轮改动已跟踪文件 | 15（**已随用户 `e8f87e3` 提交入库**）；自检轮工作区另 5 件 | `git diff --name-only` 滤 `warning:` 行 |
| 本轮新增未跟踪 java | 56 | `git ls-files --others --exclude-standard` |
| diff 规模 | 404 insertions / 202 deletions | `git diff --shortstat` |
| 测试类 / 支撑类 | 52 / 1（`ToolTestSupport.java`） | 递归计数，合计 53 文件 |
| 本轮新增测试用例 | +45 | `@Test` 计数：15（并发/链级）+30（Schema/描述符） |
| Maven 执行次数 | 23 个 log：其中 **18 次 `mvn test`**（含 5 次非 test 构建） | `logs\D50\*.log` 按 `T E S T S` 标志分口径 |
| Maven 累计耗时 | **751.381 s** | 23 件日志 `Total time:\s+([\d.]+) s` 求和（自检轮 +181.448 s） |
| 本轮改动源码件 | 10 件，全部 LF、无 BOM | 见 §4 逐件表 |

### 2.2 五类缺陷（本轮扫描新发现，均已整改）

| 编号 | 缺陷 | 实测依据 | 处置 |
|---|---|---|---|
| DEF-A | 链级墙钟预算 29000 是 catalog deadline 的**第四处手写副本** | `ToolRiskMetadata` 五件 deadline 实值 T1=5000/T2=5000/T3=8000/T4=8000/T5=8000，链上四件求和恰 29000；原式 `3L*8000L+5000L` 为同值另写 | 改为 `T2+T3+T4+T5` 求和推导，常量改名，取值恒等，H21 不破 |
| DEF-B | `ToolGuardConfigurer` javadoc 自称"不定义业务数字"，注解串内 `:4` / `:29000` 却是**藏在注解里的独立副本** | 该类无编译期常量来源 | max-inflight 内嵌 `MAX_TOOL_CALLS_PER_TURN`；max-wall-ms **去注解默认值**，由 yml 单一供给、缺键 fail-fast |
| DEF-C | `ToolExecutionService` 内错误码/文案/回包串各 5 份字面量副本；文案与 `ResultCode#SYSTEM_ERROR.msg` 逐字重复却**零 import** | 1009 行内 `"5000"`×5、同文案×5、同回包串×5 | 收敛为三 private 常量；跨包耦合不引入（pom 禁），改由测试 D-13 机器锁定一致性 |
| DEF-D | `.gitattributes` 自述规则 ② 应覆盖表格夹具目录，**实际漏列四代** | 首版仅 D46/D47；`git check-attr` 实测各代 `text: unspecified` | 仅授本代 D50；前代列为建议（见 §5） |
| DEF-E | 跨仓引用未标属主 + **一条三重路径错误** | 见 §2.3 | 分类处置，见下 |

### 2.3 跨仓引用的实测细分（推翻首轮分类）

`M3-Java\docs\evidence` 实测含 D25–D44，故 D41 **确属 M3-Java 仓**（推断升级为实测）。进一步核验暴露三类不同问题：

| 类别 | 实测事实 | 处置 |
|---|---|---|
| 有效跨仓引用（未标属主） | `D41/R01/` 与 `D41/R01/tests/` 在 M3 仓真实存在 | 注记补明属主 `M3-Java 仓`，不判悬空 |
| 三重路径错误 | `M3-Java/docs/evidence/D41` 下**无 repair 子目录**；全仓 `*atomic-claim-realdb*` 唯一命中是 `D40/repair/D40-R02-…json`。故该注记三错叠加：代目录错（D41→D40）、文件名错（d49-R02→D40-R02）、我 D49→D50 迁移时又机械改成 `d50-`（D50 的 KP14 为 NOT RUN，本仓不存在任何 d50 命名 realdb 件） | 改为"三处错误均为路径/注记错误，非数据丢失"定性，**不复述任何不可解析路径字面量**（首轮注记我曾原样保留错误路径，等于把跨仓禁词写回，已改写） |
| 生成器注记逐代失真 | `fixture-truth.json.source` 自 **D48 起**逐代复制写 `D47TableFixtureGenerator`；该类**全仓零实体**（D45 探针早已记"缺 D44TableFixtureGenerator.java"） | 仅改本代件并补双名溯源；D48/D49 属前代文件，列建议待授权 |

### 2.4 零命中与不修正项（如实记录）

- 全仓 0 个 `@SpringBootTest` / `ContextConfiguration` / `SpringExtension`——故守卫类的容器内生效性只能间接证明。
- `Z5InjectionDefenseTest:134` 断言 FormalTicketPort 引用面"9 处"，实测 10 行；**排除 `FormalTicketPort.java:13` 接口声明本身即 9**，`tool` 包内命中实测=0 亦真。判为口径未写明的注记问题，**非缺陷、不改代码**。

## 3 迭代完成情况（H15–H22）

| 条款 | 要求 | 状态 | 证据 |
|---|---|---|---|
| H15 | 分派面收敛为单一 `validate(name,json)` + 未登记名 fail-closed | **完成** | 5 个 volatile + 5 个懒加载 + 5 份内联 try/catch 全删；5 具名入口因实测 30 处调用/4 文件依赖保留为薄委托；`canonicalize` 与 URI 入口未动 |
| H16 | `ToolDescriptor` 使三处同源 | **完成** | record 六字段 + `T1..T5` + `all/of/names/hasEnabledKey`；`ToolRegistry` 5 @Bean、三执行体 @Value、`ToolRiskMetadata` 5 处字面量均引单一源 |
| H17 | 并发有界闸 | **完成** | 探针：裸执行器 32 路峰值 32 → 加闸 max=4 峰值 4 拒 28；max=8 峰值 8 拒 24 |
| H18 | 链级总耗时闸 | **完成** | 同文件 3 次调用 40/90/150ms vs 预算 200ms：第三次 TIMEOUT，首二成功 |
| H19 | 五工具错误语义 + 跨线程身份不泄漏 | **完成** | 并发 200 线程身份断言 |
| H20 | pom 依赖显式化 | **完成** | `dependency:tree` before/after 全等（168 行去版本后 DIFF=0） |
| H21 | 三上限裁决面一致 | **完成** | 次数超限→BACKEND_FAIL/"5002"、并发超限→DENIED/4030、链级超时→TIMEOUT/"5002"；§8.3 要求次数超限走 DENIED，与 H21 既有裁决冲突，按"既有契约优先"执行并登记 |
| H22 | 代际纯净 | **静态 PASS / 运行时 NOT RUN** | KP5/KP15/KP20 静态命中 0；数据路需真实 PG |

## 4 验证结果（严格三态）

| 编号 | 项目 | 命令/依据 | 结果 |
|---|---|---|---|
| V-1 | 全量回归 | `mvn -o -B -f D50\pom.xml -pl D50_TSAID test` | **PASS** 310/0/0，29.100 s，`mvn-test-R01-final-close.log` |
| V-2 | 测试链推进 | 262 → 280 → 306 → **310** | 四阶段各留日志，中间态 BUILD FAILURE 未当通过 |
| V-3 | P-1 T5 哈希锚 | 逐行比对 + 剥离注记深度相等 | **PASS**（结案，见 `t5-schema-drift.md`） |
| V-4 | P-2 夹具哈希 manifest | 逐行实算 10 条 | **PASS** 漂移行=0（归一 LF 后复验） |
| V-5 | P-3 注记纯净 | KP15/KP20 扫描 + `D50NegativeGateTest` | **PASS** 转绿 |
| V-6 | DEF-A 预算推导 | 常量改写 + 3 件测试 | **PASS** 取值恒等 29000 |
| V-7 | DEF-B 注解副本 | 源码级注解断言 | **PASS** |
| V-8 | DEF-C 字面量收敛 | 残留计数 `code = "5000";` | **PASS** =0 |
| V-9 | DEF-D 规则生效 | `git check-attr text` | **PASS** D50=`unset`、D49=`unspecified` |
| V-10 | DEF-E 跨仓注记 | 路径存在性实测 | **PASS** 悬空引用计数归零 |
| V-11 | §9 新增测试配额 | `@Test` 计数 | **FAIL** 目标 ≥56，交付 +45（15+30），差 11 件 |
| V-12 | H22 运行时数据路 | 需真实 PG + 获批建表 | **NOT RUN**（禁虚构） |
| V-13 | 真启动接线 | 需项目首个 `@SpringBootTest` | **NOT RUN**（全仓 0 个此类测试） |

本轮改动源码件实测（均 LF / 无 BOM）：`ToolExecutionService` 56736B/1018 行、`ToolInputValidator` 8858B/182 行、`ToolDefinitionFactory` 8949B/181 行、`ToolRiskMetadata` 8178B/160 行、`ToolConcurrencyGate` 6072B/143 行、`ToolDescriptor` 6367B/135 行、`ToolRegistry` 6251B/116 行、`RemoteAiChatService` 23641B/464 行、`ToolNames` 2212B/42 行、`ToolGuardConfigurer` 2451B/42 行。

## 5 已知边界与遗留事项

1. **V-11 配额差 11 件**：本轮 +45 未达 §9 的 ≥56。建议 D51 在 `ToolRegistry` 与 `ToolDefinitionFactory` 交界处补 schema 与 function-calling 的一致性用例（该组合当前仅静态锚覆盖）。
2. **D45/D48/D49 三代 `-text` 建议**：本文件自述规则 ② 应覆盖全部表格夹具目录，本轮仅授本代——同授前代会使三份前代 manifest 各凭空多出 10 行 diff，且未来 add 会把 CRLF 写入前代 blob（越 L1 动前代冻结件边界）。**需用户授权方可代处**。
3. **D48/D49 生成器注记同型失真**：两代 `PdfTableFixtureTruthTest:24` 同样写着不存在的 `D47TableFixtureGenerator`，属前代文件，未回溯。
4. **错误码源仍分散**：循环侧 `RemoteAiChatService:304-308` 落 5002、执行侧 DEF-C 后落 5002，两处字面量源不同；本段未统一（跨包引用需改 import 面，判为独立变更）。
5. **KP13 探针临时产物**：`probe\Kp13Probe.java` 与 `kp13-out.txt` 在 agent 工作区（非仓库），未入库，可清理。
6. **`docs\temp_docs\Dnn\` 占位目录名**：真实目录名字面为 `Dnn`，是任务书迁移时的未替换占位符；且 `.gitignore:40` 整目录忽略 `docs/temp_docs/`，该件不在版本控制内。
7. **H22 运行时缺口**：见 V-12/V-13。

## 6 本轮自纠（如实留痕，含被推翻的结论）

| 编号 | 事项 | 结论 |
|---|---|---|
| S-1 | **前版报告与状态件 §9 的"本仓 md 全 CRLF 惯例"前提被推翻** | 实测：主源码 java、`application.yml`、`docs\proj_docs\**` 与 `docs\evidence\**` 全部前代 md 均为 **LF**；`pom.xml` 为 CRLF；唯一 CRLF 件是用户自己的 `D50-知识笔记-*.md`（2619 处）。我前轮把"自己上轮产物是 CRLF"误当仓库惯例，据此把 `D50-01` 由 LF **主动改成 CRLF**——属引入偏差。**前版据此登记的 D36 为虚假自纠条目，予以撤回**。本轮 10 件自撰交付件已按"对齐同目录前代件"归一为 LF |
| S-2 | `.gitattributes` 覆盖面判断曾误读 | 我曾判"`*.schema.json -text` 缺 tools 目录覆盖"；实测该行是**无前缀全局模式**，已覆盖各代 tools 目录（`check-attr` 命中）。真实缺口是夹具目录漏列四代。原 D35"扫描漏扫多形态"归因随之修正：不是形态漏扫，是把 glob 语义读错 |
| S-3 | 工具名/方法名凭记忆书写 | `ToolOutcome.of` 首参实为 `Integer`、门禁消息为 `"并发额度已满"`、`ToolConcurrencyGate` 用 `maxInFlight()` 而非 `maxPermits()`、`ResultCode` 用 `getMsg()` 而非 `getMessage()`、`DeviceStatusTool` 构造器 3 参而非 4 参、`ToolNames` 无 `all()` 方法。均先失败后实测回正 |
| S-4 | 包名错误连犯两次 | `DeviceStatusTool` 实际在 `com.zl.d50.tool` 而非 `com.zl.d50.device`，我在测试类与 `ToolDescriptor.java:3` 各错一次，编译"找不到符号"才发现 |
| S-5 | 锚点批量替换吞掉相邻 import | 给 `ToolRiskMetadata` 补 import 时 `.Contains` 守卫只查命中数、未校验替换后内容，**吃掉了原有的 `import java.util.List;`**。对照 `git show HEAD:...` 确认是我引入的副作用（HEAD 有、现无），已补回。教训：`.Replace` 后必须校验目标行**存在性**而非仅命中数 |
| S-6 | 首版守卫测试含假绿 | ① `D-07` 原只比"@Value 生效值 == 描述符键"，而键字面量与常量拼出的串**本来相同**，抓不到"只改描述符、漏改注入点"的真实漂移，补源码级注解断言后暴露 ② 该断言过滤条件找小写 `enabled`，改常量后源码只剩大写 `ENABLED_KEY`，会误判"无注入行"；③ `application.yml` 实为嵌套树形，`contains("app.tool.t3.enabled")` **恒假**，改为零依赖缩进栈展平；④ `ToolNames.all()` 不存在，改用测试侧独立列举 `ALL_TOOL_NAMES`（故意与生产真值源分离书写，才能判别"两边同时漏登记"）。修正后 30/30 通过 |
| S-7 | 跨仓禁词被自己写回 | 首轮 DEF-E 注记里我**原样保留了错误路径字面量**（等于把跨仓禁词写回去），随即按实测定性改写。另 `D49` 字面量替换为 `前代` 时破坏 `前代实证` 等复合词，出现"前代代"，二次校正 |
| S-8 | PowerShell 变量大小写坑连犯三次 | `$M` 与 `$m`、`$T` 与 `$t` 是同一变量，致路径被 hashtable / `"Total time"` 串覆盖。同时修正 4 个脚本共 5 处同类失效 |

## 7 断言与交付一致性核验

- 悬空引用重扫终值：源码内 `docs/evidence/D**` 引用片段 **21 条 / 去重 15 路径**，判定 EXISTS 7 / NEVER_CREATED 8 / WRONG_PATH 0 / CROSS_REPO 6，**同路径判定冲突 0**（见 `dangling-refs.md` 终版）。8 条 NEVER_CREATED 均为前代遗留的探针件占位，本代不代处；6 条 CROSS_REPO 中 4 条在 M3-Java 仓实测存在（有效跨仓引用），2 条即便在 M3 仓亦不可解析（三重路径错误，已在注记内定性为记录错误）。本轮我新造的 `t5-schema-drift.md` 引用已落盘并在两处均判 EXISTS，未留悬空。
- 取证口径教训：前版扫描用懒配符 `*?` 把片段截断在 `docs/evidence/D50`，导致 15 条 EXISTS **假阳性**（只验到代目录而非叶子件）；改贪婪量词 + 全角/半角标点排除集 + 尾部噪声剥离后方得上述数字。单一正则命中数不可直接当结论，须配"同路径判定唯一性"自检。
- 跨仓禁词（主代码+测试，排除 target）：D49 报告所称"已清零"**不成立**——`docs\proj_docs\D47-02_*.md:11` 存在同型残留；代码面经本轮 DEF-E 改写后命中 0。
- 本报告所有数字均出自 §4 所列实测命令，无历史数字复用；`PASS/FAIL/NOT RUN` 三态严格区分，V-11 为 FAIL、V-12/V-13 为 NOT RUN，未计入通过项。


## 8 自检追加轮：被推翻的结论与新发现（18:08）

触发：用户追加指令"自检 D50 迭代是否遗漏技术文档"，并给出 §9.1 两个精确件名与输出目录。
**表层问题是缺文档，但按 §9.1/§9.2/§11.3 逐条实测后，暴露的是"以自我声明代替条款核对"。**

### 8.1 六组硬缺口（自检前实测 → 自检后）

| # | 缺口 | 自检前实测 | 自检后 |
|---|---|---|---|
| 1 | §9.1 两件技术文档件名均不符 | 仅 1 件 `D50-01_工具并发有界闸与链级墙钟预算实践.md`，主题与定位皆非 §9.1 所列 | **2 件精确件名**（23720B/349行 + 23650B/381行，均 LF） |
| 2 | §9.2 证据件缺 13 件 + 合件 | `docs/evidence/D50` 仅 26 件 | **40 件**（r01 29 / probe 7 / chain 1 / audit-samples 1 / cost 1 / iteration_records 1） |
| 3 | DoD 第 3 款测试配额 | 310，需 ≥ 265+56 = **321** → **FAIL（差 11）** | **322 PASS**（新增 `D50ConvergenceGuardTest` 12 件） |
| 4 | DoD 第 4 款五路样板量化 | `catch(TimeoutException)`=5、三元式=2、TIMEOUT 串=5 → **FAIL** | 三项均收至 **1/1/1**，`volatile Schema`=0 → **PASS** |
| 5 | §9.3 成本账字段格式 | 61 行**全部**用 `seq/ts/op/kind/…`，合 §9.3 六字段者 **0 行** → **FAIL** | 纯追加 16 行合规条目（**16 增 0 删**为证），旧 61 行原样保留 |
| 6 | `audit-samples` 命名漂移 | 被拆成 5 个分件（L368 明令禁止形态） | D50 级合件 `audit-samples\d50-tool-call-samples.jsonl`（5 行逐字合并），分件与 `index.json` 保留未删 |

### 8.2 两个新缺陷（此前未识别）

- **DEF-G｜测试回写已提交证据件。** `D50ContractConsumptionTest` 在测试期重写
  `r01/timeout-recheck.json` 与 `r01/verify/c04-schema-equality.json`，因 Map 迭代序不定，
  仅**键序**变动（`assertC`/`computedAt`、`sha256`/`runtimeEqualsOriginal` 互换），**取值完全一致**
  （`sha256=06d3024f…1004e28` 未变）。后果：跑一次测试即弄脏已提交证据件，证据不可复现。
  处置待授权（改 `LinkedHashMap` 或回写目标迁 `target/`）。
- **DEF-H｜环境变量名违反同文件自述规则。** `app.tool.t3.enabled` 取
  `${D50_TOOL_T3_ENABLED:false}`（**带代际号**），而 t4/t5 为 `${TOOL_T4_ENABLED:false}`/
  `${TOOL_T5_ENABLED:false}`；同一 yml 的 L266 注释明文"键名按 H12 命名令**不带代际号**"。
  运维后果：按 `TOOL_T3_ENABLED=true` 注入静默无效。属外部注入接口 + 跨代资产（L1），**只登记未改**。

### 8.3 本轮三次真实失败（非"未执行"，均附原始定位）

1. **`mvn-compile-DoD4.log` BUILD FAILURE**：以 `private static final String BACKEND_FAIL_PAYLOAD =`
   为锚插入新常量，但该声明跨行（等号与初始化式分行），插入点落在等号与初始化式之间致语法断裂。
2. **`mvn-test-DoD4-final.log` 2 件守卫测试失败——缺陷在我的测试代码，不在主源码**：
   - `d06`：剥掉转义反斜杠后用 `"([^"]*)"` 抓载荷，引号成对关系已变，只截到 `{`；
   - `d07`：`^\s*(?:private|…)` 中 `\s` **吞换行**，匹配起点被拽到方法之前的空行，方法体切片
     退化为仅表头一行，五路 `runGuarded` 计数全为 0（一度险些误报"支路未委托"）。
   修正后先在 PowerShell 镜像复算，再花第 18 次 mvn 配额 → 322/0/0。
3. **证据件空表**：`negative-gate-report.md` 首版因日志正则**捕获组索引取错**
   （5 组结构误取 `Groups[6]`，得 `$null`）落出一张空表——**以格式冒充内容**。重写后为
   17 类 / 102 件，筛选口径已写入该件正文。

### 8.4 扫描器自身缺陷第三次复现（方法论留痕）

同族错误已累计三次：① 枚举正则漏末位常量（把 `ToolOutcome` 7 值误判 6 值，险落错误证据件）；
② 懒配符把路径片段截断到代目录（15 条 EXISTS 全为假阳性）；③ 本轮捕获组索引（空表）。
**固化口径：每条扫描结论落件前须换一种独立方法复核；枚举类判定以运行时 `values()` 为权威。**

## 9 终版结论（取代 §1 原句）

**迭代完成，门禁 PASS——但为"补齐后 PASS"，与 §1 原句所指状态不是同一事实。**

| 层 | 结论 | 证据 |
|---|---|---|
| 代码（H15–H22） | 全部落地；DoD-4 五路样板本轮收敛 | `ToolExecutionService` 1018→**946 行**；三项指标 5→1 / 2→1 / 5→0 |
| 测试 | **322 / 0 / 0**，超 §11.3 第 3 款配额线 321 | `logs/D50/mvn-test-DoD4-final2.log` |
| 交付 | §9.1 两文档 + §9.2 证据件 + §9.3 落点 全部按字面件名齐套 | 40 件证据件、2 件文档、`iteration_records` 1 件、`cost` 1 件 |
| 预算 | `mvn test` 18 > 告警线 14，登记 **over-budget-continue**（L250：不停工） | 成本账新段首条 |
| 未闭环 | **KP14 的 SQL 级路由 + 启动接线**：全仓 0 个 `@SpringBootTest`，不持凭证 | 已给 A/B/C 处置选项，**未以 NOT RUN 充终态**（H14） |

## 10 一致性再核验（本轮所有声明对实测）

| 声明 | 核验方法 | 结果 |
|---|---|---|
| 知识笔记未被覆盖（§9.1 L349） | 字节数比对 | **77399B / 2620 行 / CRLF 2619**，与开工基线一致 ✓ |
| 成本账纯追加未改写 | `git diff --numstat` | **16 增 / 0 删** ✓；旧 61 行逐行比对原样 ✓；77 行 JSON 解析失败 0 ✓ |
| D50-01 章节骨架全覆盖 | 逐标题正则 `^## \d+ <段名>` | 概述/架构/原理/核心代码/执行流程/配置/验证/注意事项与风险 **8/8 命中** ✓ |
| 新测试类计数与报告一致 | `@Test` 计数 + 日志类级行 | 12 件，`Tests run: 12, Failures: 0` ✓ |
| 证据件目录无空目录充数 | 递归文件计数 | 6 个子目录各 ≥1 件，总计 40 ✓ |
| 交付件行尾口径 | 自撰 14 件 vs 生成 11 件分列，并与前代同路径件比对 | 自撰**全 LF**（CRLF 合计 0）；生成件 CRLF 属工具默认且与 D48 同型，**不改写**（见状态件 §12.7） ✓
| 本轮零 git 写 | `git rev-parse HEAD` 前后比对 | 仍为 `e8f87e3`（用户提交），无新 commit ✓ |
| 工作区差异构成 | 逐文件 numstat | 见下表（含 DEF-G 两件测试回写，非我主动编辑） ✓ |

| 文件 | 增 | 删 |
|---|---|---|
| `D50/D50_TSAID/src/main/java/com/zl/d50/tool/ToolExecutionService.java` | 99 | 171 |
| `docs/evidence/D50/cost/r01-cost-ledger.jsonl` | 16 | 0 |
| `docs/evidence/D50/r01/timeout-recheck.json` | 4 | 4 |
| `docs/evidence/D50/r01/verify/c04-schema-equality.json` | 2 | 2 |
| `"docs/proj_docs/D50/D50-01_\345\267\245\345\205\267\345\271\266\345\217\221\346\234\211\347\225\214\351\227\270\344\270\216\351\223\276\347\272\247\345\242\231\351\222\237\351\242\204\347\256\227\345\256\236\350\267\265.md"` | 0 | 234 |

## 11 待用户拍板（自检轮汇总，7 项）

1. **D29**：次数超限终态——任务书 `DENIED`+{4030/5030} vs 实现 `BACKEND_FAIL`+`5002`（被 2 用例双锁）。改代码还是改任务书？
2. **KP14**：A 给只读凭证补 `@SpringBootTest` 切片 / B 授权一次最小启动冒烟 / C 认可"网络+静态已证、SQL 未证"。
3. **DEF-G**：是否授权修测试回写（`LinkedHashMap` 或迁 `target/`）。
4. **DEF-H**：是否授权把 `D50_TOOL_T3_ENABLED` 回正为 `TOOL_T3_ENABLED`（跨代外部接口，L1）。
5. `ToolGuardConfigurer` L38 `max-wall-ms` **无缺省**的 fail-fast 姿态是否接受为设计（L35 却带内联缺省，两者容错不一致）。
6. D48/D49 两代生成器注记同型失真是否回溯（属 L1 动前代件）。
7. `docs\temp_docs\Dnn\` 目录名仍是未替换占位符且被 `.gitignore:40` 整目录忽略——是否回正。
