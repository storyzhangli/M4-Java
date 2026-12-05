# D52 功能轮质量报告

> 代际：D52 人工审批与审计（功能轮）｜模块：`D52/D52_MAAA`
> 口径：严格区分 `PASS`（已执行并通过）／`FAIL`（已执行但失败）／`NOT RUN`（未执行，不得读作通过）。
> 本文数字全部现算，来源随条标注。

---

## 1. 权威测试结果

| 项 | 命令 | 结果 | 证据 |
|---|---|---|---|
| 全量冷态 | `mvn -o -B -f D52\pom.xml -pl D52_MAAA clean test` | `Tests run: 512, Failures: 0, Errors: 0, Skipped: 0` / `BUILD SUCCESS` / 01:06 | `logs\D52\mvn-test-R18-full-final.log` |
| 本代新增 | 同上（含于 512） | 7 类 107 件全绿 | `logs\D52\mvn-test-R12-allsix.log`、`logs\D52\mvn-test-R17-rollback.log` |
| 前代守卫同步后 | `-Dtest=` 四类 | 41/0F/0E | `logs\D52\mvn-test-R05-h41sync.log` |

统计口径：512 = 前代迁入基线 405 + 本代新增 107。
上一代基线 `405/0/0/1`（1 skip）已失效：main 侧与守卫快照均变更，且本轮真库/容器前置本机满足，skip 实为 **0**。

### 本代七类分解

| 类 | 件数 | 结果 | 需外部依赖 |
|---|---|---|---|
| `D52ApprovalStatusTest`（U1） | 22 | PASS | 否 |
| `D52ApprovalServiceTest`（U2） | 26 | PASS | 否 |
| `D52ApprovalConcurrencyTest`（U3） | 8 | PASS | **真 MySQL** |
| `D52ApprovalApiTest`（U4） | 18 | PASS | 否（standalone MockMvc） |
| `D52ApprovalGuardTest`（U5） | 15 | PASS | 否 |
| `D52ApprovalContextSliceTest`（U6） | 12 | PASS | 真 MySQL + PG + `PG_VECTOR_PASSWORD` |
| `D52ApprovalRollbackTest` | 6 | PASS | 真 MySQL + 容器 |

任务书下限 ≥78，实交 **107**。

---

## 2. 通过项（按判据）

| 判据 | 结论 | 证据 |
|---|---|---|
| 需求① 三态 + 模型不能自批 | PASS | `GR-10`/`GR-11`（零调用边）+ `AP-13`/`AP-14`（零请求体）+ `GR-08`（双闸独立） |
| 需求② 六类场景全覆盖 | PASS | `D52-01 §2.2` 矩阵 |
| 需求③ 状态图 / API / 审计样例 | PASS | `D52-01 §4`、`D52-02 §3`、`kp33`/`concurrency-approval.md` |
| CAS 并发唯一胜者 | PASS（真库） | `CN-01` 带谓词 1 胜；`CN-02` 去谓词 16 胜；`CN-03` 峰值驻留 ≥2 |
| 审计写失败 → 业务回滚 | PASS（真库回查） | `RB-02`：`draft_status` 仍 `PENDING_APPROVAL`；`RB-03`：库面 0 残留且确有 1 次尝试 |
| 审计只追加（运行时注册面） | PASS | `CS-10`：INSERT 恰 1，UPDATE/DELETE 各 0，只读 ≥5 在册 |
| 建表结构对账 | PASS | `ddl-exec-log.txt`：14 列列序逐字一致、4 索引、`created_at` 无 ON UPDATE、幂等二次 `AUTO_INCREMENT` 0→0 |
| H41 守卫全同步 | PASS | 11 处（见 §4） |
| 无回归 | PASS | 全量冷态 0F 0E |
| 越权动作 | 未发生 | 无 git 写；除建表+列注释外无库变更；未删任何用户文件 |

---

## 3. 失败与修复轨迹（本轮跑出的每一次红）

全部已修，此处保留过程——失败序列本身就是证据。

| 轮次 | 结果 | 红点 | 定性 |
|---|---|---|---|
| R06 | 48/4F | `extractCasSql` 空串；枚举基数 `,?$` 漏末项 | 测试侧提取逻辑 |
| R07 | U1 2F | `toUpperCase()` 后断言小写子串 | 测试侧自相矛盾 |
| R08 | 55/2F1E | AP-06 得 4090（固定常量 vs 系统时钟）；`TableController` 路径猜错；本仓无 `agent` 包 | **测试设计缺陷** + 事实假设错误 |
| R09 | 101/1F2E | 控制器反射得 null（AOP 代理）；MyBatis `Ambiguity` 强转 | 运行时真相 + 测试侧 |
| R11 | 101/1F | 语句双键注册致重复计数 | 统计口径 |
| R13 | 506/1F | **CB-2 配置命名空间断言未同步** | **前轮同步清单漏一维** |
| R14 | 506/0F | — | 修毕 |
| R17 | 6/0F | （R16 曾 RB-03 1F：断言「审计表不留行」却量桩调用次数） | 口径错位，已拆两事实分锁 |
| R18 | **512/0F/0E/0skip** | — | 权威基线 |

### 由测试抓到、而非测试写错的两个真实缺陷

| # | 缺陷 | 影响 | 处置 |
|---|---|---|---|
| 1 | 审计 Mapper 继承 `BaseMapper` → `deleteById`/`updateById` 在 MyBatis 注册表**确实在册** | 「审计只追加」仅在约定层成立；误调即原地改写权责凭证，且声明面守卫 `GR-12` 为绿 | 去继承，写面收成 1 条显式 `@Insert`（`CS-10` 锁运行时真值） |
| 2 | 前轮 H32②「构造性恒红」判断使用了错误的大小写形态 | 导致提出「收窄判据/改名/记 FAIL」三选一的伪问题 | 按判据原文重扫得 0/1/0；改 catch 形参名清零，三选一作废（`GR-13`/`GR-14` 固化） |

---

## 4. H41 同步点：报 10 处，实为 11 处

| 维度 | 前代件 | 同步内容 | 前轮是否列出 |
|---|---|---|---|
| 枚举面 | `D51DraftGuardTest` | 代际 token 白名单；本代件前缀；G-04 值序 1→3；`fromValue("APPROVED")` 由必抛改等值；新增 `EXPIRED` 必抛锁；补 import | 是 |
| 枚举面 | `D51TicketDraftIdempotencyTest` | S-13 DisplayName；基数 1→3 | 是 |
| 错误码面 | `D51ContractTest` | C-04 DisplayName（断言体不变） | 是 |
| 端点面 | `Z5InjectionDefenseTest` | 57→59；守卫分布快照增 `TicketApprovalController.java = 3L` | **否（本轮补）** |
| 配置命名空间面 | `D51ConfigBindingGuardTest` | CB-2 白名单扩 `{draft, approval}`；叶键基线 4 | **否（R13 才暴露）** |

前轮报 10 处补丁，实为 11 处。漏的两处说明：**同步点枚举要按维度清单过，不能按记忆过**。维度清单见 `D52-02 §6.1`。

最险的一条不是红，是**会翻转的绿**：`D51DraftGuardTest:115` 原断 `fromValue("APPROVED")` 必抛；扩值后 APPROVED 合法，若不同步，它会继续绿而契约已反。

---

## 5. NOT RUN / 未验证项

**本轮 NOT RUN 为空**（512 件 0 skip）。但下列结论的成立**依赖本机环境**，换机复跑会转为 NOT RUN，不得读作通过：

| 项 | 依赖 | 换机后果 |
|---|---|---|
| `U3` 并发唯一胜者 | MySQL 可达 + `one_ticket_draft`/`one_ticket_approval_audit` 存在 | `Assumptions` 跳过 |
| `U6`/`RB` | 同上 + PG 可达 + `PG_VECTOR_PASSWORD` 已注入 | 容器起不来即跳过 |
| 建表结构对账 | 同上 | 只能证文件存在，不能证表存在 |

**未执行的动作**（非疏漏，是边界）：

- `git add/commit/push`：A-22 禁，只出 commit 文案（`D52-01 §12`）。
- 除 A-17 建表与列注释外的任何库变更。
- 删除任何文件——含临时件，按你明令全部保留。
- 未跑真机端到端 HTTP 冒烟（`ACCESS_ENABLED=true` 起容器 + curl 全链）：`U4` 用 standalone MockMvc 覆盖了响应码与折叠链，但**真实 Servlet 容器下的完整链路本轮未跑**。列为下代建议。

---

## 6. 已知边界与遗留风险

| # | 事项 | 性质 | 出处 |
|---|---|---|---|
| 1 | 审批端点缺省配置下恒拒绝，需 `ACCESS_ENABLED=true` | 设计取舍，非缺陷；**待你确认（Q2）** | `D52-01 §3.2` |
| 2 | 未发真 HTTP 4xx/5xx，401/403 折叠为 4030 | 偏离任务书；**待你确认（Q3）** | `D52-01 §3.1` |
| 3 | 列注释 ALTER 可能越出 A-17 字面授权 | 已执行、可回滚、before 原文留证；**待你裁决（Q1）** | `D52-01 §5.2`、`ddl-rollback.sql` |
| 4 | 草稿表表级写面宽于「唯一写路径」字面宣称 | 已收窄表述为「裁决路径唯一」并锁引用面；**是否真收窄到表级待定（Q4）** | `ADR-7` |
| 5 | 控制器 fail-closed 与同仓既有范式不一致 | 刻意，已 `GR-06` 双向锁死 | `ADR-5` |
| 6 | 审计 `request_id` 无上下文时保留 null（继承资产折空串） | 刻意差异，为区分「无上下文」与「空串」 | `D52-01 §11.2` 第 6 条 |
| 7 | `cfg_map_scan.ps1` 的 `-YmlPath` 参数无效（硬编码 D50/D51） | 继承件缺陷，已另写自算件替代 | `D52-01 §11.2` 第 4 条 |
| 8 | 上轮遗留 DEF-S（8 代审计静默丢失）/ DEF-T（4 张缺表）本代未处置 | 待你裁决（Q5） | `D52-01 §11.1` |
| 9 | `audit-samples` 6 件中 5 件件名仍含 `d50` | 前代留痕，按「禁覆盖」纪律保留原名 | `kp38-naming-scan.md` |
| 10 | 成本账本代首批追加曾写出 12 个非法 JSON 行 | 已修（路径改正斜杠），前 19 行前代留痕未动；教训固化为「JSON 串内禁裸反斜杠」 | `r01-cost-ledger.jsonl` seq 34 |

### 建议下代新增门禁（四条）

1. 凡继承 `BaseMapper` 且声称「只追加/只读」的 Mapper，断言必须在**容器层读 MyBatis 注册表**，不得只扫声明方法。
2. 守卫同步点枚举固定四维：端点面 / 枚举面 / 错误码面 / **配置命名空间面**。
3. 断言涉及时钟者，基准必须由被测代码所用同一时钟派生；禁固定常量 + 系统时钟。
4. 证据脚本取配置值必须限定命名空间作用域，并与容器实测绑定值交叉核对。

---

## 7. 交付清单核对

| 交付物 | 要求位置 | 实交 | 状态 |
|---|---|---|---|
| 文档1 全量信息与操作 | `docs\proj_docs\D52` | `D52-01_人工审批与审计_全量信息与操作.md`（30,987 B / 550 行 / 纯 LF / 无 BOM） | PASS |
| 文档2 说明与操作实践指南 | 同上 | `D52-02_人工审批与审计_说明与操作实践指南.md`（19,054 B / 397 行 / 纯 LF） | PASS |
| ADR（本代新增） | 同上 | `D52-03_审批状态机与审计设计决策记录ADR.md`（15,895 B / 249 行 / 纯 LF） | PASS |
| 证据件 | `docs\evidence\D52\r01` | 13 件（含 `ddl-rollback.sql`、`kp33`、`kp36`、`kp38`、`endpoint-ledger-delta`、`frozen-hashes`、`concurrency-approval.*` 等） | PASS |
| 成本账 | `docs\evidence\D52\cost` | 34 行，seq 1-34 连续，逐行可解析，纯 LF | PASS |
| 日志 | `logs\D52` | R05~R18 共 9 件本轮新增 | PASS |
| 临时件（禁自动删） | `docs\temp_docs\D52` | `D52DdlExec.java`、3 个 ps1 等全部保留 | PASS |
| main 侧代码 | 模块源码树 | 6 新增 + 5 修改，编译通过 | PASS |
