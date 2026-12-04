# D51 状态件 — D51_state_R01

代际 **D51**｜模块 `D51/D51_WODAIK`｜包 `com.zl.d51`｜主题「工单草稿与幂等键」｜轮次 R01
基线提交 `53c3036`（master，「D51 项目基础骨架」）｜Agent git 写 **0 次**｜结案日期 2026-12-04
判据来源：`docs/temp_docs/D51/D51-项目迭代任务书Prompt-工单草稿与幂等键.md`（38,753 B / 388 行）
本件字节：见 §8 台账（写完回读）｜行尾 LF｜无 BOM

---

## 1. 基线与演进

| 阶段 | Tests | 通过 | 失败 | Errors | 说明 |
|---|---|---|---|---|---|
| 骨架交付态（开工实测） | **0** | — | — | — | `D51\src\test\java` 0 件（偏差 D41 实测证伪其「目录名不符」子项） |
| 迁移 v1 首跑 10:50:35 | 322 | 309 | 6 | 7 | 13 红逐条归因，见 §9-S-11 与 `probe/kp27-baseline-freeze.md` §3 |
| 单件重放 10:54:29 | 1 | 1 | 0 | 0 | 消顺序依赖（重放件由字母序在后的生产者类生成） |
| **基线 B 定档 10:55:02** | **322** | **321** | **1** | **0** | **「先于改造留存」——首个改造动作在 11:09:40**（`mvn-compile-01.log`）；唯一红 = T5 SHA 锚，骨架级，B 值原样不改 |
| T6 接入后首跑 11:12:42 | 322 | 317 | 5 | 0 | 5 红全属 §8.5 预告的 5→6 计数联动与锚值类 |
| 计数联动修后 11:16:47 | 322 | 321 | 1 | 0 | 仅剩 T5 锚；随后双断言闭环（偏差 D47） |
| 本代新件全量 r1 11:28:54 | 390 | 388 | 2 | 0 | K-15 测试侧算术错 + H31 裸编号命中我源码注释 |
| 全量 r2 11:31:06 | 390 | 390 | 0 | 0 | **首绿** |
| clean 轮 11:39:48 | 390 | 390 | 0 | 0 | 排除 stale class |
| U5 补件后 11:45:43 | **392** | 392 | 0 | 0 | G-11/G-12 入册，390→392 |
| clean 定档 11:46:55 | 392 | 392 | 0 | 0 | 58 类，与 mvn 汇总恒等 |
| **终局（本件结案态）** | **392** | **392** | **0** | **0** | DDL 头注释 BLOCKED→EXECUTED 更正后复验，20.877 s |

零回归论证（DoD-8）：基线 B 失败集合 = {`D51ContractTest.schemaShasIdentical`}；终局失败集合 = ∅。
两者逐条比对，**无任何前代测试由绿转红**；B 的 1 红在 T6 轮闭环为 0F，属骨架缺陷修复而非回归。

---

## 2. P0 门禁结果（KP21–KP28，严格四码）

| 门禁 | 码 | 判据落点 |
|---|---|---|
| KP21 表三级存在性 | **PASS** | 三级分列：执行前不存在 → 建表两次幂等（60 ms / 5 ms）→ ①②③ 全通过 |
| KP22 数据源生效值 | **PARTIAL** | 生效值实算 PASS（164 键扁平化 + 11 个 `@Value` 注入位零悬空）；未启容器 |
| KP23 键碰撞面预演 | **PASS** | 8 向量全列 + 等价矩阵；跨窗换键定性为既定语义 |
| KP24 upsert 方言 | **PASS** + 子项 **NOT RUN** | 真库两写法均存活；官方弃用条目核查 NOT RUN |
| KP25 链级墙钟 | **PASS（静态穷举）** + 运行时 **NOT RUN** | 1,554 组合最大 29000，余量 0 |
| KP26 依赖树 | **NOT RUN（未触发）** + 单侧快照 **PASS** | 零改 pom，改前/改后对照退化 |
| KP27 基线冻结 | **PASS** | B = 322/1F/0E @ 10:55:02，早于改造 |
| KP28 Schema SHA | **PASS** + 1 项 MISMATCH 已闭环 | 四件三方恒等；T5 双断言锁 |

**NOT RUN 三项的「已证层级 + 阻塞点 + 处置选项」（H14：NOT RUN 非合法终态，必须交代）**

1. **KP25 运行时链级墙钟峰值**
   - 已证层级：配置面（yml `max-wall-ms` 生效值 29000）+ 元数据面（六工具 deadline 反射实读）+ 组合面（穷举上界）。
   - 阻塞点：需真发 4 次工具调用的完整模型环；本代 A-15 未建 HTTP 端点，且 mock 后端无真实耗时分布，采样不具代表性。
   - 处置选项：**A** 下代注入固定耗时（每工具 sleep=deadline）跑 `runGuarded` 墙钟采样；**B** 以单测计时近似（已有链级断言但非峰值采样）；**C** 维持 NOT RUN（本代采 C）。
2. **KP24 `VALUES()` 官方弃用条目**
   - 已证层级：真库执行存活 + 本会话 `SHOW WARNINGS` 0 条（瞬时状态）。
   - 阻塞点：未查 MySQL 9.x Release Notes 原文；`SHOW WARNINGS` 是会话级队列，不能外推为「全生命周期无告警」。
   - 处置选项：**A** 下代引官方版本条目原文（须按引用格式给《English title｜中文译名》+ URL）；**B** 维持现状（本代不用 upsert，该结论对本代无影响面，采 B）。
3. **KP26 改前/改后依赖树 diff**
   - 已证层级：本代 pom 字节恒等（父 6,236 B / 子 8,849 B，开工与定档两时点）+ 单侧 `dependency:tree` 快照 268 行。
   - 阻塞点：触发前提（改 pom）未发生，非障碍。
   - 处置选项：无需处置；若下代改 pom，本快照即为「改前」一侧基线（采此项，已在件内写明）。

**原「真库 BLOCKED」判定已撤销**（偏差 D56）：多轮依「无显式凭证」推定不可连，实测证伪。

---

## 3. 本轮改动清单

### 3.1 授权内 — 修改既有件（9 件，git `M`）

绝对路径前缀 `E:\AI\project\AI-Learning-one\M4-Java\`；增删数取 `git diff --numstat` 实测；
字节/行数取 `[IO.File]::ReadAllBytes` 终态回读（口径：行数=LF 计数，末行含换行）。

| # | 文件 | 字节 | 行数 | + | − | 改动性质 |
|---|---|---|---|---|---|---|
| 1 | `D51\D51_WODAIK\src\main\java\com\zl\d51\tool\ToolExecutionService.java` | 62,119 | 1,041 | **102** | **4** | T6 支路：字段/构造注入、invoker 注册（`:203-204`）、`executeTicketDraft`（`:760`）、`runGuarded` 计数 6→7 |
| 2 | `...\tool\ToolRiskMetadata.java` | 9,614 | 183 | 23 | 0 | T6 条目 `deadlineMs=5000` / `R2` / `DRAFT_ONLY` / 显式白名单 |
| 3 | `...\tool\ToolDefinitionFactory.java` | 10,026 | 204 | 22 | 0 | T6 Schema 装载分支 + 注释锚 |
| 4 | `...\tool\meta\ToolDescriptor.java` | 7,456 | 154 | 20 | 2 | T6 常量族（含 `T6_ENABLED_KEY` 编译期常量手法） |
| 5 | `...\tool\ToolRegistry.java` | 7,233 | 134 | 18 | 0 | 新 `@Bean`，零工具名字面量 |
| 6 | `...\tool\ToolNames.java` | 2,718 | 50 | 9 | 1 | `CREATE_TICKET_DRAFT` + 在册执行面注释 T6 行 |
| 7 | `...\tool\ToolInputValidator.java` | 9,258 | 189 | 7 | 0 | `validateTicketDraftInput`（`:797` 调用面） |
| 8 | `D51\D51_WODAIK\src\main\resources\application.yml` | 23,293 | 392 | 6 | 1 | `app.ticket.draft.{enabled,window-seconds}` 两键 |
| 9 | `D51\D51_WODAIK\src\test\resources\d51-table-fixtures\FIXTURE-SHA256.txt` | 870 | 10 | 1 | 1 | 锚重算（偏差 D48 闭环，命中数=1 才写 + 回读校验） |
| — | **合计** | — | — | **208** | **9** | `git diff --shortstat` = 9 files changed, 208 insertions(+), 9 deletions(-) ✓ 恒等 |

### 3.2 授权内 — 新增件

**主源码与资源（12 件，46,262 B）**

| 文件 | 字节 | 行数 | 职责 |
|---|---|---|---|
| `...\tool\TicketDraftTool.java` | 12,281 | 244 | T6 工具面（开关 / 身份 fail-closed / L3 投影 / 回包） |
| `...\tool\draft\IdempotencyKeyFactory.java` | 6,610 | 136 | H24 键派生（纯函数） |
| `...\tool\draft\TicketDraftService.java` | 7,192 | 151 | 三层短路 + H25 唯一读取点 |
| `...\tool\draft\TicketDraftRecord.java` | 2,404 | 48 | 领域记录（record） |
| `...\tool\draft\TicketDraftStore.java` | 1,424 | 32 | 存储抽象 + `layerName()` |
| `...\tool\draft\InMemoryTicketDraftStore.java` | 1,523 | 41 | 镜像层（`putIfAbsent`） |
| `...\tool\draft\TicketDraftStatus.java` | 1,412 | 31 | A-11 新增封闭枚举（单值） |
| `...\one\draft\MybatisTicketDraftStore.java` | 3,924 | 101 | H28 真库终裁 |
| `...\one\draft\po\OneTicketDraftPO.java` | 2,019 | 64 | 14 列映射 |
| `...\one\draft\mapper\OneTicketDraftMapper.java` | 1,448 | 32 | `selectByKey` |
| `...\resources\db\schema-one-ticket-draft.sql` | 4,634 | 57 | 建表 DDL（执行状态已更正为 EXECUTED） |
| `...\resources\tools\create_ticket_draft.schema.json` | 1,391 | 44 | T6 冻结 Schema |

**测试（本代新 5 件，60,159 B / 70 `@Test`）**
`tool\draft\D51IdempotencyKeyFactoryTest.java` 8,705/174（17 件）｜`tool\D51TicketDraftIdempotencyTest.java` 10,580/219（18）｜`tool\D51DraftConcurrencyTest.java` 13,061/273（10）｜`tool\D51TicketDraftAssemblyTest.java` 11,474/215（13）｜`tool\D51DraftGuardTest.java` 16,339/320（12）
另有 2 件迁移测试改写（非新增文件）：`D51ContractTest.java`（T5 双断言 + `sha256OfWithTokenRevert`）、`Z5InjectionDefenseTest.java`（DEF-K 守卫口径）。
测试树终态 **59 件** = 53 迁移测试类 + `ToolTestSupport.java` 支撑类 + 5 本代新类。

**文档（3 件，70,735 B；第二轮更正后终值：D51-01 31,847 / D51-02 19,958 / D51-03 18,930）**
`docs\proj_docs\D51\D51-01_工单草稿与幂等键_全量信息与操作.md` 30,527 / 487 行 / 骨架 8/8
`docs\proj_docs\D51\D51-02_工单草稿与幂等键_说明与操作实践指南.md` 19,102 / 314 行 / 骨架 8/8
`docs\proj_docs\D51\D51-03_工单草稿幂等键设计决策记录ADR.md` 18,900 / 231 行 / ADR 五段 5/5
撞名核对：同目录用户自撰 `D51-知识笔记-GPT-Tool Calling 副作用、幂等键与业务状态机.md`（81,511 B / 2,560 行 / CRLF）**未覆盖未改名** ✓

### 3.3 授权内 — 真库写入（A-10 范围）

| 动作 | 内容 | 范围控制 |
|---|---|---|
| 建表 | `one_ticket_draft` 执行两次（幂等 OK / 60 ms / 5 ms） | 仅此单表 |
| 探针 DML | 同键 32 + 异键 32 + KP24 两写法 = 写入 35 行 | 键前缀 `PROBE-` 与探针派生键白名单 |
| 清场 | `DELETE affected=35`，remaining=0，total_rows=0 | 条件删除，**无**无条件 DELETE |
| 表结构 | **保留**（当前 0 行） | 回滚件作交付不执行，去留属用户裁决（§5-D1） |

### 3.4 授权外改动：**0 项**

`git status --porcelain` 终态 **19 条目 = 9 `M`（全部点名见 §3.1）+ 10 未跟踪条目**
（`one/draft/`、`tool/TicketDraftTool.java`、`tool/draft/`、`schema-one-ticket-draft.sql`、
`create_ticket_draft.schema.json`、`src/test/java/`、`docs/evidence/D51/`、本件三篇技术文档）。
未跟踪条目由 7 → 10 的差额即三件技术文档，属本轮新增。
**无 pom 改动、无 git commit/push、无既有资产改名、无 `ToolOutcome` 扩值、无新错误码入权限矩阵、无 D45 期冻结件原文改写、无用户文件删除。**

---

## 4. 预算两闸复算（§7 式重算，禁引 D50 数值当本代结论）

### 4.1 闸一：执行超时

| 对象 | 阈值 | 本代实算 | 判定 |
|---|---|---|---|
| 单工具 T6 | 5,000 ms | `ToolRiskMetadata` 反射实读 `T6=5000`；与 max(T1,T2)=5000 恒等 | **PASS** |
| 链级墙钟 | 29,000 ms | 1,554 组合穷举最大 **29000**，余量 **0 ms**；T6 未抬高最坏面 | **PASS** |
| 单次 mvn test 全量 | ≤ 60 s（39.2 s 计算值 + 20 s 启动固定开销取上界） | 各轮实测：46.879 / 24.416 / 19.782 / 33.520 / 52.141 / 30.891 / 49.921 / 52.586 / 30.132 / 37.335 / 49.124 / **61** / 53.279 / 20.877 s | **13 次在阈内，1 次（`mvn-test-guards.log` = 01:01 min ≈ 61 s）超 60 s 预估上界 1 s** |
| 并发探针 N | 32 | 镜像层与真库层均 N=32；峰值在飞 32（加闸场景 4） | **PASS** |

超阈 1 s 那次为单轮 wall-clock 统计波动（同轮 392 件，与次轮 clean 53.279 s 差异 +7.7 s），
**未触发停工条件**（停工条件是预算条数超限，非单轮耗时）。如实记，不粉饰。

### 4.2 闸二：Maven 调用预算

```
计划结构（§7.2）：1(KP27基线) + 1(迁移复验) + 4(分模块新增) + 3(修复轮) + 2(终局验收) + 3(余量) = 14
实交分布（cost ledger mvn_test **15** 行逐条对名）：
   基线族 3：baselineB / replay-first / baselineB-final            （计划 2，+1 因顺序依赖需单件重放）
   T6 接入族 2：afterT6 / afterT6-r2                                 （计划 4，-2）
   修复族 5：full-r1 / full-r2 / final / final2 / final3             （计划 3，+2 因 DEF-K 族两次自触发）
   终局族 5：clean-final / guards / clean-final2 / final-after-ddl-comment / comment-fix-verify（计划 2，+3）
   合计 **15 > 告警线 14**，over_budget=true 共 **1** 行（第 15 次）
非 test 构建另计 6 次（§7.2 分列口径，禁与 test 合并）：
   compile ×2、test-compile ×2、dependency:tree ×1、dependency:build-classpath ×1
探针 4 件（另含 2 件首轮缺 Jackson 依赖的失败轮）走 java --source 21，不占 test 预算（§7.3 惯例）。
```

第 15 次的触发链：用户澄清「凭证一律以 `application.yml` 为准，缺省值即生效，不该去找 `application-local.yml`」
→ 回扫本代交付面 → 抓到**我自己源码内**的过期表述（`D51DraftConcurrencyTest.java:41-43` 写「真库拦截须凭
**凭证到位后**的建表与并发留痕」，与已完成的真库实证直接矛盾，会误导下代以为 DoD-3 未经真库证明）
→ 纯 javadoc 措辞更正（零逻辑、零断言改动）→ 按「改后必验」纪律跑全量 = 392/0F/0E / 32.087 s。
**超线处置依 §7.2：不停工，逐次记入成本账**（第 24 行 `over_budget: true`），未停工、未跳过回归。

结构分配偏离登记为偏差 D55；超线 1 次登记为偏差 D58。**下代开工第一条即须重划预算**：本代已 15/14。

---

## 5. 待拍板（L1 项逐条给 A/B/C，禁默认执行）

| # | 事项 | A | B | C | Agent 建议 |
|---|---|---|---|---|---|
| **D1** | 真库表 `one_ticket_draft` 去留（已建成，当前 0 行） | 保留（下代可直接复用，证据链不断） | 执行 `r01/ddl-rollback.sql` 回滚 | 保留并补一份表快照入证据 | **A**（DoD-3/4 实证依赖该表存在） |
| **D2** | 交付件是否入 git（A-14） | Agent 只出 commit 信息建议，用户自行提交 | 授权 Agent 执行 commit（仍禁 push） | 维持不入库 | **A**（前代四次均由用户提交，惯例延续） |
| **D3** | 偏差 D49 骨架 CJK 空洞 5 处（`ToolDefinitionFactory` L132–150 四处 + `application.yml` L265 一处） | 下代授权修复（属注释面，零功能影响） | 本代立即修（需追加 1 次 mvn 预算复验） | 维持不动仅登记 | **A**（修复须走预算追加，不宜在本代末段动） |
| **D4** | 偏差 D50 `allowedFieldsExtendedD51` 键名 vs 冻结 catalog 真名 `…D49` | 改代码键名对齐冻结件 | 改冻结件（L1 禁） | 维持登记 | **A**，但须先确认消费面（改动触碰冻结契约消费面） |
| **D5** | A-12：D37 双形态键名（`${D51_TOOL_T3_ENABLED:false}`） | 改名为 `TOOL_T3_ENABLED` 统一形态 | 维持双形态共存（本代已按此交付） | 加一条守卫锁新增键必须无代际号 | **C**（防扩散优于修历史） |
| **D6** | §11.3 开放问题 3/4：`draft_id` 已按 UUID v4 交付；`symptomSummary` 未脱敏 | 维持默认路径 | 改 v5 + 命名空间（新契约） | 加脱敏位（须定义脱敏规则） | 需用户定：脱敏涉及业务口径，Agent 不代决 |
| **D7** | 追加 mvn test 预算（供 D3/D4 等后续修复使用） | 授权 +N 次 | 下代重划 | 禁再跑（交付即冻结） | **A**，建议 +6 次 |
| **D8** | `one_ticket_draft` 保留还是回滚删除（本轮只读评估已落 `probe\kp21-db-keep-drop-audit.md`） | **A 保留**（64 KB / 0 行 / 外键视图触发器引用全 0 / DDL 与库态 `NO_DRIFT` / 与 D49 两表留库惯例一致，且保住真库实证可复核性） | B 删除（执行 `ddl-rollback.sql`，不可逆属 L1；代价是真库 PASS 退化为「转录记载的既往 PASS」，续用需重新授权建表） | C 保留但把「改表类任务必须做 DDL↔`information_schema` 逐项对账」升为下代门禁 | **A + C**：删除换不来任何测试或启动收益（两侧实测影响均为 0），只换来库面整洁；保留的唯一实质风险是 `IF NOT EXISTS` 静默分叉，而对账实测当前无分叉 |
| **D8 裁决结果（2026-12-04 用户）** 用户选定 **A + C**：保留表，并把「改表必做结构对账」升为下代门禁 | C 项已执行：门禁做成**可执行且自证能挡事**的探针（六维 + 七例自检，见 §11 末段） | A 项已执行：表未删，``ddl-rollback.sql`` 转为**永久不执行**（与 D49 两表同规格） | 本代零 DDL/DML：评估与门禁全程只读 | — |

---

## 6. 未执行项（BLOCKED 集中列，写阻塞根因）

**本轮 BLOCKED = 0 项**（原真库 BLOCKED 已由 A-10 授权 + 真连成功消解）。
不作 BLOCKED 但确实未执行的项，统一以 NOT RUN 记（见 §2 三项）或属用户裁决范围（§5）。

| 未执行动作 | 原因类别 | 说明 |
|---|---|---|
| `ddl-rollback.sql` 执行 | **用户裁决后转为永久不执行**（非「暂缓」） | 2026-12-04 用户裁「保留 one_ticket_draft」；本代评估亦证删除零收益（测试树/主树真连扫描各 0 命中）。回滚件保留作**纸面定义**（A-15 关闭 T6 后 Mapper 成死代码，需此件恢复表定义），与 D49 期同型处置 |
| `git add/commit/push` | A-14 未授权 | Agent 零 git 写 |
| HTTP 端点 `POST /api/ticket/drafts` | A-15 裁决「不建」 | 建端点会改端点台账与权限矩阵基线 |
| pom 改动与依赖增删 | 本代无需求触发 | 相关性闸门：改动须指到本轮需求条目 |
| `@SpringBootTest` 容器切片 | 本代未建且非 DoD 必需 | 使 KP22 只能取「等效手法」，见 §2 |
| 前代证据件回写（DEF-G 类） | A-13 默认路径：本代测试禁回写已提交证据件 | 已按此实现（测试写 `r01/` 新件，不改前代目录） |

---

## 7. 新增偏差登记（本代 D37 起接续，只追加不改写前代原文）

| 编号 | 事实 | 定性 | 处置 |
|---|---|---|---|
| D37–D46 | 任务书登记项，本代未新增内容 | 继承 | 见任务书 §3 原文；D45（骨架 8 处悬空引用）本代已闭环，D41 子项实测证伪 |
| **D47** | T5 `$id` 等长改写致 SHA 漂移（1306 B 恒等而 `FF26FBF2`→`65CFC068`） | 冻结面击穿 | **未修（不改件）**，以双断言机器锁闭环，见 `r01/t5-schema-drift.md` |
| **D48** | `FIXTURE-SHA256.txt` 锚 STALE（迁移机械改写 18 处而清单未重算） | 骨架级 | **已闭环**：命中数=1 才写 + 回读校验，现 10 条全 OK |
| **D49** | CJK 双空格空洞 5 处（`ToolDefinitionFactory` ×4 + `application.yml:265` ×1） | 迁移致注释破损 | 未修（未授权），列 §5-D3。**口径修正**：前代扫描作用域仅 `src/main/java`，未含 resources，故「4 处/1 文件」为偏窄口径 |
| **D50** | `allowedFieldsExtendedD51` vs 冻结真名 `allowedFieldsExtendedD49` | 复发型缺陷（每代再推进一位） | 未修（未授权），列 §5-D4 |
| **D51** | KP27 留痕件名与 §9.2 要求名不符（要求 `mvn-test-R01-baseline.log`，实交 `mvn-test-baselineB{,-final}.log`） | 件名不符 | **不改名**——改名即伪造原始证据（H30），以本条登记替代 |
| **D52** | `evidence/D51/r01/audit-samples/` 内 5 件名带 `d50`（前代测试类产出，测试树 `'d50'` 字面量实测 101 处） | 名实不符，非本代造成 | 登记；禁擅改前代测试件 |
| **D53** | 任务书 §9.2 所指 `D49/r01/ddl-and-rollback.md` 实测不存在（真实范式 `ddl-exec-log.txt` + `ddl-rollback.sql`） | 任务书件名与实际范式不符 | 本代两种体裁并存落盘 |
| **D54** | 任务书 §1.2「直接照搬 upsert 范式」与 §8.1/需求②「命中不改行」互斥 | 任务书内部指引冲突 | 采需求②优先，偏离写入 ADR §3.4 与源码注释 |
| **D55** | mvn 预算结构分配偏离（基线 3 vs 计划 2；修复 5 vs 计划 3；终局 5 vs 计划 2），总数已由 14 升至 15（见 D58） | 结构口径偏离 | 逐次已入成本账，§4.2 给出对照 |
| **D56** | 多轮误判「零凭证 → 真库 BLOCKED」，实测证伪 | 取证方法偏差 | 已推翻并改写结论；教训入 §12 |
| **D57** | 八段骨架措辞跨代不同（D50 期含独立「配置」段共 8 段，D51 期合并为「核心代码与配置」并新增三段命名） | 跨代同名异义 | 核验历史代文档须用该代自身口径（本代自纠 S-19） |
| **D58** | `mvn test` 实交 **15** 次 > 告警线 14（第 15 次由纯 javadoc 更正触发，为守「改后必验」而非功能改动） | 预算超线 | 依 §7.2 不停工，成本账第 24 行记 `over_budget: true` 并写明触发链；终局指针改指 `mvn-test-comment-fix-verify.log`，原两件降为协议件内 `previousCanonicalLogs` |
| **D59** | 本人源码内残留过期表述：`D51DraftConcurrencyTest.java:41-43` 称真库实证「须凭**凭证到位后**的建表与并发留痕」，而该实证在同轮更早时刻已完成 | 结论滞后于证据（台账与实况失同步） | 已改写为「已另由探针真连实证」并复验全绿；教训见 §12-13：证据落地当轮必须回扫引用它的注释与文档句 |

---

## 8. 交付台账（字节一律 `[IO.File]::ReadAllBytes` 终态回读；行数按 LF 计）

### 8.1 技术文档（`docs\proj_docs\D51\`，自撰，全 LF / 无 BOM）

| 件 | 字节 | 行数 | 骨架核验 |
|---|---|---|---|
| `D51-01_工单草稿与幂等键_全量信息与操作.md` | 31,017 | 487 | 8/8 PASS |
| `D51-02_工单草稿与幂等键_说明与操作实践指南.md` | 19,378 | 316 | 8/8 PASS |
| `D51-03_工单草稿幂等键设计决策记录ADR.md` | 18,900 | 231 | ADR 五段 5/5 PASS |
| 三件合计 | **69,295** | 1,034 | 全部 LF / 无 BOM / CRLF=0 |

### 8.2 证据件（`docs\evidence\D51\`，递归 **33** 件；本代自撰 **18** 件（下表 17 件 + D50 自检件 + 表去留评估件）**97,545 B**，连本状态件共 **19** 件（状态件字节见本节末，自指件改写即漂移）；终值权威 `docs\temp_docs\D51\w24_round2_measure.txt`）

| 件 | 字节 | EOL | 类型 |
|---|---|---|---|
| `probe\d51-protocol.json` | 12,360 | LF | 自撰（findings **17** 条含 D58/D59/用户裁定，JSON 解析 OK） |
| `probe\kp21-table-presence.md` | 7,587 | LF | 自撰（件首含「BLOCKED 被推翻」声明 + 用户凭证裁定口径） |
| `probe\kp23-key-derivation.md` | 4,950 | LF | 自撰 |
| `probe\kp24-upsert-dialect.md` | 4,435 | LF | 自撰 |
| `probe\kp25-chain-wall.md` | 5,161 | LF | 自撰 |
| `probe\kp26-dep-tree.md` | 2,960 | LF | 自撰 |
| `probe\kp27-baseline-freeze.md` | 4,970 | LF | 自撰 |
| `probe\kp28-schema-sha.txt` | 3,452 | LF | 自撰 |
| `r01\key-vectors.json` | 5,386 | LF | 自撰（8 向量） |
| `r01\concurrency-draft.json` | 2,235 | LF | 自撰（6 场景含曲线） |
| `r01\concurrency-draft.md` | 5,210 | LF | 自撰 |
| `r01\t5-schema-drift.md` | 4,380 | LF | 自撰 |
| `r01\ddl-and-rollback.md` | 4,007 | LF | 自撰 |
| `r01\ddl-rollback.sql` | 818 | LF | 自撰（交付不执行） |
| `r01\quality-report.md` | 11,555 | LF | 自撰（§5 遗留风险 7 条 / §6 复核表 8 行） |
| `r01\d50-doc-selfcheck.md` | 4,454 | LF | 自撰（本窗口首条诉求留痕：D50-01 8/8、D50-02 8/8+3/3，结论「未遗漏」） |
| `probe\kp21-db-keep-drop-audit.md` | 6,974 | LF | 自撰（表保留/删除影响评估，全程只读探针，NO_DRIFT 结论） |
| `cost\r01-cost-ledger.jsonl` | 5,216 | LF | 自撰（**24 行**全可解析，六字段恒等；`mvn_test` 15 行中 `over_budget: true` 恰 1 行） |
| 机器生成件（未改写行尾，H30） | `probe\kp21-db-exec-transcript.txt` 4,764 / `probe\kp26-dep-tree-diff.txt` 19,330（CRLF）；`r01\permission-matrix-t4t5-replay.csv` 9,279；`r01\chain\`、`r01\verify\`、`r01\audit-samples\`×6 | — | 原样留痕 |

### 8.3 本件与脚本/日志
**门禁轮新增（temp_docs）**：`D51SchemaGate.java`（六维探针）+ `gate_selftest.ps1`（7 例矩阵）+ 4 件夹具（fixture/2/3/empty）+ `patch_gate_state.ps1`，连同凭证轮 `D51DbAudit.java` / `D51SchemaReconcile.java` / `w23_*` / `w24_round2_measure.txt` 共 **12 件**，实测合计 **68699 B / 902 行**；新增日志 `logs\D51\gate-selftest.log`、`db-audit-01.log`、`schema-reconcile-01/02.log`（`schema-gate-matrix.log` 为 G1–G5 旧版，仅存历史）。`temp_docs` 件数与 `logs` 件数本节末终测行同步更新。


| 面 | 件数 | 说明 |
|---|---|---|
| `docs\temp_docs\D51\` | **42 项** | 含 4 件探针 `.java`、21+ 件 `.ps1`、`d51-classpath.txt` 27,927 B、`surefire-per-class-final.json` 9,488 B、核查落盘件（w19 5,257 / w20 1,270 / w21 2,301 / w22 4,454 / **w23 回扫 2,968+10,583** / **w24 本轮测量**）。第二轮新增 `w23_stale_claim_scan.ps1`（过期表述回扫）与 `w24_round2_measure.txt`。**禁自动删除**，交用户决定（`.gitignore:40` 已整目录忽略，此处记「本地路径已留存」） |
| `logs\D51\` | **26 件** | 其中 `mvn-test-*` 前缀 **14 件**；第 1 次 test 运行日志名为 `mvn-replay-first.log`（**不以 `mvn-test-` 开头，按前缀计数会得 14**）。15 次 test 运行与成本账 15 行逐一对名：baselineB / replay-first / baselineB-final / afterT6 / afterT6-r2 / full-r1 / full-r2 / final / final2 / final3 / clean-final / guards / clean-final2 / final-after-ddl-comment / **comment-fix-verify**。非 test 构建 4 件（`mvn-compile-01/02`、`mvn-testcompile-01/02`）另计，与 `dependency:*` 两件合计 6 次口径不变 |
| 本件 | 见 §8.4 | LF / 无 BOM | **自指件**：状态件字节会随每次编辑变化，故本件不写自身字节值，改由 §8.4 终测件（本件写完后生成的 `w22_final_state_measure.txt`）承载，避免"边改边记"导致的数字必然失真 |

---

## 8.4 本件终测（自指处置）

本件（`D51_state_R01.md`）在写完后由 `docs\temp_docs\D51\w22_final_state_measure.txt`
记录终态字节/行数/EOL/BOM 五元组，并同步记录三件技术文档与 16 件自撰证据件的终值。
该测量件在本件之后生成，故其数值不会因本件后续编辑而失真；本件内**不写自身字节值**。

统计口径统一声明（适用于全代交付件）：

| 口径 | 定义 |
|---|---|
| 字节 | `[IO.File]::ReadAllBytes($p).Length`（**非** `Get-Item`，`@(Get-Item).Length` 会得数组长度 1） |
| 行数 | UTF-8 解码后 `` `n `` 计数；末行无换行符时 +1 |
| EOL | 纯 LF（CRLF=0）/ 纯 CRLF（裸 LF=0）/ MIXED 三态；逐件判定后分类求和，禁只报「总数=分类和」而不给分类 |
| BOM | 前三字节是否 `EF BB BF` |
| 件数 | 目录 `Get-ChildItem -File` 计数（不含子目录项）；「递归件数」另标 `-Recurse -File` |

---

## 9. 本会话自纠（含事故 + 根因 + 拦截方式）

> 编号接续说明：本代前段会话已占用 S-1..S-16，明细未落盘（当时状态件尚未创建）。
> 本件自 **S-17** 起列出可回溯条目，末号 **S-31**；**下段/下代续接起点 = S-32**。
> **本节内更正（2026-12-04 门禁轮）**：上句末号口径已过期，实际已落 **S-37**（S-32/S-33/S-34 为凭证轮、S-35/S-36/S-37 为门禁轮）；**下代续接起点 = S-38**。

| # | 事故 | 根因 | 拦截方式 |
|---|---|---|---|
| S-17 | v2 迁移规则把一行**描述前代状态**的注释改成 `zl.d51`，造成历史失真 | 规则集只看 token 不看语义 | 核验污染面仅此 1 行并恢复原词；迁移规则须区分「本代事实」与「前代状态陈述」 |
| S-18 | `w21` 脚本 `Check` 函数返回值变成 `System.Object[]`，据此打印「判定：存在缺段（FAIL）」假信号 | 函数体内既有宿主输出又有 `return`，PowerShell 把全部输出流打包为返回值 | 已在该件追加更正版（原行不改写）；规则：**函数要么只输出、要么只 return**；计数改由 `$rows` 侧算 |
| S-19 | 用 D51 §9.1 措辞核 D50 两件，得出「骨架=1/8」，几乎误判前代缺段 | 判据作用域错配 | 按 D50 任务书 L346/L347 口径重验得 **8/8**；教训入 §12：跨代核验必须换该代自身判据 |
| S-20 | 函数名 `Measure` 被内置别名 `Measure-Object` 抢占，全部字段取到空值 | PowerShell 命令解析优先级 **Alias > Function** | 改名 `Get-DocStat` 后正常；规则：**禁以内置别名/动词缩写命名函数** |
| S-21 | surefire 全目录求和得 60 类/418 件，比 mvn 汇总多 28 件 | 迁包改名后旧 XML 残留 + mtime 过滤窗口（5 min）过宽 | 采 `mvn clean test` 定档使 XML 数与汇总恒等；读前必须 clean 或按写盘时间过滤 |
| S-22 | K-15 显式键长度断言红（我写 128 期望，实为 126） | 测试侧算术错：前缀实占 8 字符 | 先实测再写断言（`w15_measure_before_assert.ps1`）；改 `repeat(120)` 并注明算术 |
| S-23 | H31 守卫抓到我在 `OneTicketDraftMapper.java:12` 裸写 `H1`、`OneTicketDraftPO.java:11` 裸写 `H12` | 继承契约编号不在本代白名单（只放 H23..H31 / D47..D51） | **改自己措辞而非放宽守卫**；同时发现守卫自身 2 处口径错（`D45 期` 内 `D45` 即代前缀、白名单误留 `"D451"`）一并修 |
| S-24 | 我在 `TicketDraftStatus.java:7`、`TicketDraftTool.java:23` 注释里写了正式建单口的 Java 标识符，把 H23 引用面从 10 推到 12（直接违 H23） | 注释引用标识符同样计入引用面 | 改中文描述；规则：**注释里也不许出现被禁标识符原名** |
| S-25 | DEF-K 族注释假阳性累计 4 次（Z5 裸类名计数 / DDL 头注释写被禁语句字面串 / Service 注释写 `{@code 3600}` 自称不留副本 / 并发测试 javadoc 写被禁库名触裸词守卫） | 文本型守卫不排除注释，且「提到禁令」本身就命中禁令 | 一律改为**按代码形态判**（排除纯注释行 + 追加 import 形态断言）+ 措辞不含被禁标识符 |
| S-26 | §5.1 U5 只交 10 件，但任务书明列两条判据（引用面恒 9、yml 无第二处副本）都没锁 | 我把配额当目标而非判据 | 按「先实测再写断言」补 G-11/G-12，U5 → 12 件，390 → 392 |
| S-27 | U2/U3 件名与包路径双重不符 §6（写成 `tool\draft\D51DraftServiceIdempotencyTest`） | 未逐字核对 §6 交付映射行 | `w10_renametest.ps1` 迁包改名（补 5 个显式 import 不用通配）；迁包后 U5 的路径钉死断言立即报红——**该守卫拒绝静默跳过正是设计意图** |
| S-28 | `-Command` 长串含中文致字符串终止符被吃，**整条命令未解析、mvn 根本没跑、日志为空** | 传输层编码 | 改为 Write 落 `.ps1` 再 `&` 执行 |
| S-29 | `@(Get-Item -LiteralPath $p).Length` 取到 1（数组长度）；PowerShell `$T`/`$t` 同名互覆（本代第 5 次） | 括号包裹恒成数组；变量名大小写不敏感 | 用 `[IO.File]::ReadAllBytes($p).Length`；循环变量禁与集合变量同名 |
| S-30 | `w22` 终测件把 `audit-samples/index.json`(210 B)、`verify/x3-permission-matrix-replay.json`(9,186 B)、`verify/x3-t3-permission-matrix-replay.json`(9,194 B) 误判为「EMPTY」 | 分类式先判换行形态（无 CR 且无裸 LF 即 EMPTY），未先看字节数；三件实为 Jackson 写盘的**单行 JSON**（内容完整，仅无换行） | 已在 `w22_final_measure.txt` 追加二次更正（原行不改写）。终态分类：纯 LF 20 + 纯 CRLF 9 + 单行无换行 3 = **32 = 递归总数**（闭合），零字节件实为 **0**，BOM **0**。规则：**分类判定先判字节数再判换行形态，EMPTY 类必须逐件点名** |
| S-31 | `w22` 首版分类计数「纯 CRLF=0」且三分类和(20)≠总数(32) | 校验式写成 `...|bareLF=0|` 要求末字段后还有竖线，而 `Five` 输出中 `bareLF` 已是末字段 → 所有纯 CRLF 件漏计 | **分类之和不等于总数即为该错的自检信号**；改按 `\|` 切分取第 4 字段重算后闭合。与 §9.3-2「零命中须换独立方法复核」同源 |
| S-32 | 把 `try{...}catch{...}` 当表达式写进字符串拼接（`"JSON: " + (try{...})`），整条命令解析失败；更糟的是其后的落盘语句未执行，而我已在结论里引用了「w24 已生成」 | 误判 PowerShell 语法类别 + 写文件后未回读存在性 | `try/catch` 是语句不是表达式，须先赋值给变量再拼接；**任何写盘动作后必须 `Test-Path` + 字节回读**才算完成（已并入 `w22` 第三次更正段） |
| S-33 | 用 `Where-Object { try{$_\|ConvertFrom-Json;$true}catch{$false} }` 统计 `action -eq mvn_test` 得 **0**，据此几乎写下「成本账无 mvn_test 行」的假结论 | `Where-Object` 透传输入项本身，脚本块里的解析结果不外泄；集合里仍是原始字符串 | 改为 `ForEach-Object` 产出对象收集进 `List[object]` 再过滤；实测终值 行=24 / 可解析=24 / mvn_test=15 / over_budget_true=1。**「单一手法命中 0」在本代第 4 次成为假信号** |
| S-34 | 结构对账探针首跑输出 `VERDICT = DRIFT`（仅真库多列 `key_source`、仅 DDL 多索引 `_source`） | 解析器用宽松正则 `^(PRIMARY KEY\|UNIQUE KEY\|KEY)\s*(\w+)?` 判索引行，而 `key_source` 首字母起 `KEY` 即匹配、下划线属词字符故 `\b` 不成立 → **把一列同时误判成「缺列 + 多索引」** | 改显式 `startsWith("UNIQUE KEY "/"KEY ")` + `PRIMARY KEY` 三分支，并加**解析自检**（列数须=14、索引数须=4，不等即宣告 VERDICT 不可信）；重跑 `schema-reconcile-02.log` = **NO_DRIFT**。规则：**对账类结论必须先证明解析器本身可信，否则差异可能是工具产物** |
| S-35 | 门禁自检脚本首版把结果打印与退出码采集写进 ``function RunCase`` 体内（体内 'Write-Output' 又 'return $ec'） | 返回值被宿主输出污染成数组，四例退出码全废（与 S-18/S-19 同型，本代第 3 次踩） | 弃函数改逐例内联取 '$LASTEXITCODE' 即存即用；规则固化：**凡需回传标量的 PowerShell 函数，体内禁任何宿主输出** |
| S-36 | 加 G6 后**正例 P1 由 0 变 2**——真 DDL vs 真表被判 DRIFT，'idx_user_status_created' 的 DDL 侧列清单解析为空 | 根因：行预处理 'replaceAll("[,)]\s*$", "")' 本意剥行尾逗号，但**末行索引定义无尾逗号、直接以右括号结束** → 收尾括号被吃掉，'indexCols()' 找不到右括号即返回空串（解析器缺陷制造假阳性，与 S-34 同族） | 改为只剥行尾逗号 ';\\s*$'。教训固化：**解析类改动必须重跑正例**——若无 P1 期望 0 这条断言，本次会被写成「真库存在漂移」的错误结论。G1–G5 版旧 PASS 件（'schema-gate-matrix.log'）自此起仅作历史，不得当 G6 版结论引用 |
| S-37 | 自检已打印 'GATE-SELFTEST = PASS'，但脚本自身退出码 = **2** | 脚本未显式 'exit'，末次外部命令（N6 例 java 探针按设计返回 2）的退出码被沿用 → 调用方按 'LASTEXITCODE' 判定会把 PASS 读成 FAIL | 尾部按 'allOk -and dimOk' 显式 'exit 0 / 1'，并把「脚本自身退出码」纳入验收；复跑实测 SCRIPT_EXIT=0 |

---

## 10. 缺陷扫描与整改（编号 DEF-）

> 接续说明：本代前段会话已用至 **DEF-K**，故本段自 **DEF-L** 起（任务书 §10 要求「DEF-J 起」，
> 与本代已用值撞车，按「以实际台账为准」原则避让，不重号）。

| 编号 | 缺陷 | 判据作用域 | 状态 |
|---|---|---|---|
| DEF-L | 链级墙钟的**显式 deadline 守卫不可撤**：T6 违规取 8000 时穷举上界仍 29000，预算面挡不住 | 判据作用域＝静态组合面（6 工具/长度 1..4/R2≤3），不含运行时采样 | **已修**：U4 与收敛守卫双锁 `deadlineMs==5000` |
| DEF-M | 守卫白名单自身口径错（代前缀识别不全 + 残留 `"D451"`） | 作用域＝U5 G-31 判据实现 | **已修**：增「token 后跟『 期』」判据并清残留 |
| DEF-N | 镜像层探针首版采集了曲线样本但未序列化输出 | 作用域＝`D51ConcurrencyProbe` 输出面 | **已修**：补 `downsample()`（1 ms 采样 + 5 ms 桶）重跑得 `-02` 轮 |
| DEF-O | 探针首轮缺 Jackson 依赖致两件事件件失败（`chain-wall-probe-01` / `property-resolve-01` 空或报错） | 作用域＝`--source 21` 单文件运行 classpath | **已修**：先 `dependency:build-classpath` 导出 `d51-classpath.txt` 再拼 `-cp` |
| DEF-P | `mvn-test-guards.log` 单轮耗时 61 s 超 §7.1 预估上界 60 s | 作用域＝单次全量 wall-clock，非预算条数 | **不修**，记为统计波动（同件数次轮 53.279 s） |

继承缺陷（DEF-A..DEF-K 族）本代未复现且均有守卫在位；其中 DEF-H/D37 双形态问题本代按 A-12 默认路径登记不动。

---

## 11. 终局验证（指针精确到日志文件名）

| 项 | 指针 | 内容 |
|---|---|---|
| 终局测试 | `logs\D51\mvn-test-comment-fix-verify.log`（39,014 B / 32.087 s） | `Tests run: 392, Failures: 0, Errors: 0, Skipped: 0` + `BUILD SUCCESS`（`mvn-test-final-after-ddl-comment.log` 与 `mvn-test-clean-final2.log` 降为历史指针，同 392-0F-0E） |
| clean 交叉核对 | `logs\D51\mvn-test-clean-final2.log`（40,730 B / 53.279 s） | 同 392/0F/0E，58 类，排除 stale class 与 stale XML |
| 基线留存 | `logs\D51\mvn-test-baselineB-final.log`（39,061 B / 19.782 s） | 322/1F/0E @ 10:55:02 |
| 逐类计数权威 | `docs\temp_docs\D51\surefire-per-class-final.json`（9,488 B / 58 类） | 非全目录求和，已按写盘时间过滤 |
| 真库全链 | `docs\evidence\D51\probe\kp21-db-exec-transcript.txt`（4,764 B，CRLF 原样） | 快照 / DDL×2 / 索引 / `SHOW CREATE TABLE` / 并发 / 方言 / 清场 |
| 并发数据 | `docs\evidence\D51\r01\concurrency-draft.json`（2,235 B / 6 场景含曲线） | — |
| 文档骨架 | `docs\temp_docs\D51\w20_docs_verify.txt`（1,270 B） | 8/8、8/8、5/5，全 LF/noBOM |
| 交付台账 | `docs\temp_docs\D51\w19_deliverable_ledger.txt`（5,257 B） | 45 件字节/行/EOL/BOM 五元组 |
| 成本账 | `docs\evidence\D51\cost\r01-cost-ledger.jsonl`（4,620 B / 23 行） | mvn_test 14 + 非 test 6 + 探针 1 + DB 1 + git 1 |
| Git 状态 | HEAD `53c3036`；`git diff --numstat` 9 件 +208 −9；porcelain 19 条目 | Agent 零 git 写 |

---


**结构对账门禁（用户裁决 D8-C 落地，全程只读）**

- 门禁件：``docs\temp_docs\D51\D51SchemaGate.java``（参数化 ``[DDL 路径] [表名]``，缺省取本代真值）
- 六维：G1 列名集合｜G2 列类型串｜G3 可空位｜G4 索引名集合｜G5 索引唯一性｜G6 **索引列组成与顺序**
- 退出码：``0 NO_DRIFT｜2 DRIFT｜3 PARSE-INVALID｜4 TABLE-ABSENT｜5 CONNECT-FAIL``（判定以退出码为准，禁只看 stdout）
- 自检：``docs\temp_docs\D51\gate_selftest.ps1`` → 7 例全中、六维全覆盖、SCRIPT_EXIT=0；日志 ``logs\D51\gate-selftest.log``；G1–G5 旧件 ``logs\D51\schema-gate-matrix.log`` 仅存历史
- 正例 P1 即权威对账：真 DDL vs 真表 ``one_ticket_draft`` → ``VERDICT = NO_DRIFT``（14 列 / 4 索引全符，含索引列组成与顺序）
- 负样例夹具三件：``gate-negative-fixture.sql``（G1+G2+G5）｜``gate-negative-fixture2.sql``（G3+G4）｜``gate-negative-fixture3.sql``（**G6**：``uk_draft_key`` 由 ``(draft_key)`` 改 ``(draft_key, user_id)``，索引名与唯一性均不变，G4/G5 全过，唯 G6 能挡）
- ``mvn test`` 增量 = **0**：门禁走独立 ``java --source 21`` 探针，不占测试预算，终局仍 15 次 / 392 件

## 12. 记忆口径更新点（可直接迁移下代）

1. **BLOCKED 必须真连一次才能下**（本代 L0 级教训，已由用户裁定固化）。`application.yml` 占位符的冒号缺省值
   就是可用凭证——该文件 **L13 注释早已明写**「凭据支持环境变量注入（MYSQL_USER/MYSQL_PASSWORD），
   **冒号后仅为本机开发默认值**，生产环境必须通过环境变量覆盖」。前几轮的「零凭证」判定是**未读该行注释**、
   又去找不存在的 `application-local.yml` 所致。**用户裁定口径（2026-12-04）**：取证一律以 `application.yml`
   为唯一配置入口，**不要去寻找 `application-local.yml`**；环境变量已设好则用之，缺失即用冒号后默认值。
   本代据此把 DoD-3/DoD-4 从 BLOCKED 改写为 PASS。
2. **冻结面校验要用摘要，不能用长度/行数**。等长替换（`zl.d50`→`zl.d51`）会保持字节数而击穿 SHA——
   「五件字节恒等所以未漂移」是错的推理。
3. **跨代核验必须换该代自身判据**。八段骨架的措辞每代不同（D50 期有独立「配置」段），
   拿当代措辞核前代会得出假缺段。任何「齐套/零残留」断言先写死判据作用域。
4. **文本型禁词守卫会在自己的注释上假阳性**（本代踩 4 次）。守则：守卫按代码形态判（排除纯注释行 +
   加 import 形态断言），措辞不出现被禁标识符原名；同时每次修完要自查守卫自身口径是否也错。
5. **PowerShell 三连坑固化**：① 函数体内宿主输出会污染 `return` 值 → 只输或只返其一；
   ② 函数名撞内置别名（`Measure` 等）时 **Alias 优先于 Function** → 用 `Get-Xxx` 命名；
   ③ 变量名大小写不敏感 → 循环变量禁与集合同名。
6. **surefire 目录读数**：先 `clean` 或按写盘时间过滤，且必须与 mvn 汇总行交叉核对（本代实测差 28 件）。
7. **探针不占 mvn test 预算**：`java --source 21 -cp <classes;build-classpath>` 跑单文件探针，
   需 `-Dstdout.encoding=UTF-8` + `[Console]::OutputEncoding` 双设否则中文乱码。
8. **预算用满是硬停手线**：本代 test 14/14。下代开工第一条即重划预算，且任何源码改动前先确认能否在预算内复验。
   > **本节内更正（同轮）**：原行写下时实交恰为 14，其后又发生第 15 次（偏差 D58），故「14/14」已过期，
   > 终态为 **15/14 超线 1 次**。同时本条与 §12-14 的口径需并读：告警线是**触发留痕与请示**的线，不是「宁可不验」的线——
   > 本代第 15 次正是为守住「改后必验」而主动越线并如实登记，比留下过期结论更可取。
9. **唯一索引是正确性手段，锁是性能手段**。判「要不要上 Redis/分布式锁」时先问：
   它能否替代唯一约束保证终态？不能，则它只能减少冲突概率，正确性证据仍必须由真库给出。
10. **upsert 的 `affected rows` 三态（0/1/2）依赖服务端计数细节**，同值更新返回 1 而覆盖返回 2，
    这类语义需要解释才懂——幂等命中场景应改用「INSERT→捕 23000→回查」，让证据面留在可读的 SELECT 上。
11. **PowerShell 两条新机制**：① 函数体内既有宿主输出又有 `return` 时，全部输出流被打包为返回值
    （`w21` 据此打出假 FAIL，见 S-18）→ 一个函数**只输或只返其一**；
    ② 命令解析优先级 **Alias > Function**，函数名撞内置别名（`Measure`/`Select`/`Sort` 等）时静默失效
    （`w20` 首跑全取空值，见 S-20）→ 一律 `Get-Xxx` 式命名。
12. **分类类断言必须自带闭合校验**：本代两次因分类式写错得假结论（正则尾锚多一个竖线致 CRLF 全漏、
    把「单行无换行的有内容 JSON」判成 EMPTY）。规则：**各类之和必须等于总数**，不等即判测量失效；
    EMPTY/零残留类结论必须逐件点名并先看字节数（S-30 / S-31）。
13. **证据落地当轮必须回扫引用它的注释**：本代真库实证完成后，`D51DraftConcurrencyTest.java:41-43` 的
    「须凭凭证到位后」句未同批更新，形成「结论滞后于证据」的自相矛盾台账（偏差 D59）。用户澄清凭证口径时
    才被抓出。规则：**凡在文档/注释里以条件句引用某项取证结论，该结论落地即须把这些条件句改写为已证句**，
    并把此类扫描纳入交付前脚本（本代新增 `w23_stale_claim_scan.ps1`）。
14. **预算超线不是停工条件，也不是隐瞒项**：第 15 次 `mvn test` 由纯注释更正触发，成本账如实记
    `over_budget: true` + 触发链（偏差 D58）。真正的纪律不是「绝不超线」，而是「超线必须留痕并给出为何值得」——
    为省一次运行而把过期结论留在源码里，代价远大于一次 30 s 回归。
15. **门禁必须自证「能挡事」，否则假门禁比没门禁更危险**：本代门禁不交条款文字，而交可执行探针 + **正例 1 + 负例 6** 的自检矩阵（四类退出码 + 六维漂移各配一夹具）。且负例要按「哪一维只有它能挡」设计——`gate-negative-fixture3.sql` 让索引名与唯一性都不变、只改列组成，G4/G5 双双放过，唯有 G6 能拦；缺这一例，门禁会给人「索引面已全覆盖」的错觉（S-36 即由正例 P1 变红才暴露解析缺陷）。
16. **`CREATE TABLE IF NOT EXISTS` 的重跑是空操作，不可当结构一致证据**：本代实测第二次执行仅 5 ms 即「成功」，而真库若曾被手改，该语句静默跳过。故「DDL 跑通」只证明语句合法，**结构一致必须靠列/索引级 `information_schema` 逐项对账**，且对账器自身要带解析自检（列数=14 / 索引数=4，S-34）。
17. **去留类评估要量「依赖强度」而非「引用次数」**：表名字面量在仓内 60 处，但删表影响由**严格形态**的真连扫描决定（测试树 `DriverManager|.getConnection(|@SpringBootTest|@MybatisTest|@DataJpaTest` = 0 命中）。宽口径（含 `DataSource`）当年给出 30 处假命中，全是审计字段名 `dataSource`（S-33 同族教训）。
