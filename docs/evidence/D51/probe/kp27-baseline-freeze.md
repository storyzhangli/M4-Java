# KP27 — 改造前测试基线冻结（B 值先于任何 D51 改造留存）

判定：**PASS**。基线 B = **322 件 / 1 Failure / 0 Errors**，定档时刻 `2026-12-04 10:55:02`
（`logs/D51/mvn-test-baselineB-final.log`），**早于**本代任何主源码改造（首个改造动作是 11:09:40 的
`mvn-compile-01.log`，见 §4 时间线）。B 值有 1 红，已逐条归因（非「基线如此」）。

## 1. 前提事实

D51 骨架交付时 `D51/D51_WODAIK/src/test/java` 实测 **0 件**（骨架提交 `53c3036` 只含主源码与夹具资源）。
任务书 §4 KP27 要求先做 D50→D51 定向迁移并跑通得基线 B，且「B 须先于任何 D51 改造留存」，
理由点名 D50 seq=2 未冻结导致 5 个失败含自造红混入的教训。

迁移源：`D50/D50_TSAID/src/test/java/com/zl/d50/**` 共 54 件，迁后目标包 `com.zl.d51.**`（54 件）。

## 2. 命令与原始输出

```powershell
# PowerShell 7
$env:JAVA_HOME='D:\SoftwareInstall\JDK\JDK21'
mvn -o -B -f D51\pom.xml -pl D51_WODAIK test
```

两轮原始汇总行（逐字，含时间戳与日志字节）：

| 轮次 | 日志 | 时刻 | 汇总行 | 结果 |
|---|---|---|---|---|
| 迁移 v1 | `mvn-test-baselineB.log`（54,203 B） | 10:50:35 | `[ERROR] Tests run: 322, Failures: 6, Errors: 7, Skipped: 0` | BUILD FAILURE / 46.879 s |
| 单件重放 | `mvn-replay-first.log`（3,720 B） | 10:54:29 | `[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` | BUILD SUCCESS / 24.416 s |
| 迁移 v2 定档 | `mvn-test-baselineB-final.log`（39,061 B） | 10:55:02 | `[ERROR] Tests run: 322, Failures: 1, Errors: 0, Skipped: 0` | BUILD FAILURE / 19.782 s |

## 3. v1 的 13 个红逐条归因（禁记为「基线如此」）

v1 失败集合（`[ERROR]` 行点名，共 13 个方法）：

| # | 失败方法 | 归因类 | 根因 |
|---|---|---|---|
| 1–8 | `PdfTableFixtureTruthTest` 的 8 个方法 | **迁移自造**（我的规则集遗漏） | 未覆盖 9 个夹具文件名字面量；且 Windows 反斜杠形态 `com\zl\d50` 未纳入替换规则，致 54 件全部落错目录（`javac` 不校验「目录=包名」，故静默通过编译，只在此类暴露） |
| 9 | `TextTableExtractorTest.pipeTableStructureAndCells` | 迁移自造 | 裸 `.contains("d50")` 形态未被规则覆盖 |
| 10 | `TextTableExtractorTest.samePageSameHeaderMustNotLink` | 迁移自造 | 同上 |
| 11 | `D51SchemaDescriptorGuardTest.t5SchemaDiffersFromD49OnlyInAnnotationKeywords` | 迁移自造 | 断言内前代件路径字面量未替换 |
| 12 | `D51NegativeGateTest.replayLandsInNewArtifact` | **顺序依赖，非缺陷** | 该断言读取的重放件由字母序排在其后的 `D51T4T5MatrixReplayTest` 生成；surefire 按字母序执行 → 首跑时无件。处置：先单跑生产者类（见 §2 单件重放行，1/0/0），产出 `r01/permission-matrix-t4t5-replay.csv` 后复跑即绿 |
| 13 | `PdfTableFixtureTruthTest.fixtureManifestIntegrity` | **骨架级** | 夹具目录内 `fixture-truth.json` 的 `d50-`→`d51-` 被机械改写 18 次，而 `FIXTURE-SHA256.txt` 未随之重算 → 锚 STALE。已按「命中数=1 才写 + 回读校验」修回，清单现 10 条全 OK |

v2 修正后仅剩 1 红：

| 失败方法 | 归因 | 处置 |
|---|---|---|
| `D51ContractTest.schemaShasIdentical:51` | **骨架级，非迁移问题**：T5 `query_spare_stock.schema.json` 的 `$id` 在骨架代际扁平化中被 `zl.d50`→`zl.d51` 等长改写，SHA 由 `FF26FBF2…` 漂移至 `65CFC068…` 而字节数仍 1306；测试内锚仍是 D50 值 | **B 值原样留存不改**（改了就不是「改造前基线」）。该红在 T6 轮（11:12–11:45）以双断言闭环：本代实测 `65cfc068` + 件内 token 反向还原后必等于 D50 基准 `ff26fbf2`，见 `r01/t5-schema-drift.md`（偏差 D47） |

## 4. 时间线证明「B 先于改造」

| 时刻 | 动作 | 证据 |
|---|---|---|
| 10:50:35 | 迁移 v1 首跑 322/6F/7E | `mvn-test-baselineB.log` |
| 10:54:29 | 生产者类单件重放 1/0/0 | `mvn-replay-first.log` |
| **10:55:02** | **基线 B 定档 322/1F/0E** | `mvn-test-baselineB-final.log` |
| 11:09:40 | 首次主源码编译（T6 改造开始） | `mvn-compile-01.log` |
| 11:12:42 | T6 接入后首跑 322/5F | `mvn-test-afterT6.log` |

改造后 5 红全部点名归因（`schemaShasIdentical` / `d10_deadlineMs…` / `d11_enabledKey…` /
`registryHoldsExactlyFiveOrderedNames` / `readonlyIdentitySnapshot`），均为「5→6 计数联动」与锚值类，
属 §8.5 预告的同批必改项，**不含任何前代测试自身回归失败** ⇒ DoD-8（H21 零回归）成立。

## 5. 判据作用域

- 「322 件」口径 = surefire `Tests run` 汇总（`@Test` 方法数，非文件数）。
- 「13 个红」= v1 的 `Failures(6) + Errors(7)` 之和，逐方法点名，非估算。
- 迁移件数 54 = 源目录 `.java` 文件数（含 1 个支撑类 `ToolTestSupport`），与「53 类 + 1 支撑类」同义。
