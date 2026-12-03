# 负向门禁报告（D50 R01）

终态取自最后一次全量回归 `logs/D50/mvn-test-DoD4-final2.log`：[INFO] Tests run: 322, Failures: 0, Errors: 0, Skipped: 0

## 守卫/负向类分布（按测试类，由日志现算）

| 测试类 | @Test 数 |
|---|---|
| `com.zl.d50.prompt.PromptTemplateControllerGuardTest` | 5 |
| `com.zl.d50.sync.CitationTruthDefenseTest` | 5 |
| `com.zl.d50.tool.D50ConcurrencyAndChainGuardTest` | 15 |
| `com.zl.d50.tool.D50ConvergenceGuardTest` | 12 |
| `com.zl.d50.tool.D50NegativeGateTest` | 9 |
| `com.zl.d50.tool.D50T4T5MatrixReplayTest` | 1 |
| `com.zl.d50.tool.DeviceStatusSessionOwnershipTest` | 4 |
| `com.zl.d50.tool.PermissionMatrixM1M10Test` | 10 |
| `com.zl.d50.tool.T3BoundaryTest` | 8 |
| `com.zl.d50.tool.T3MatrixReplayTest` | 2 |
| `com.zl.d50.tool.ToolCallbackBoundaryGuardTest` | 2 |
| `com.zl.d50.tool.X3PermissionMatrixReplayTest` | 2 |
| `com.zl.d50.tool.X5ExecutionFailureTest` | 7 |
| `com.zl.d50.tool.X6LoopGuardTest` | 3 |
| `com.zl.d50.tool.Z3FaultManualAuthzSemanticsTest` | 9 |
| `com.zl.d50.tool.Z5InjectionDefenseTest` | 3 |
| `com.zl.d50.web.OneVectorIndexControllerGuardTest` | 5 |

小计 **17 个类 / 102 件**。筛选口径（写明以便复核）：类名匹配
`Negative|Guard|Boundary|Deny|Authz|Ownership|Matrix|Defense|Injection|X5|Permission`；
全模块共 53 个测试类执行，即负向面占 102/322 件。

## 正向 / 负向的三态判定

| 门禁 | 正向证据 | 负向证据 | 判定 |
|---|---|---|---|
| 入参白名单（H2/H3） | 合法入参落 SUCCESS/EMPTY | `D50NegativeGateTest` 9 件；身份字段剥离单记 `ignoredIdentityKeys` | PASS |
| 越权（H19） | 授权域内 ALLOW | 矩阵回放 `permission-matrix-t4t5-replay.csv`（145 行；日志原文 `MATRIX-D50 cells=144 ALLOW=105 mismatch=0`） | PASS |
| 并发上界（H17） | 低于上界正常执行 | `assertThrows(ToolRejectedException)` + `DENIED` 断言 | PASS |
| 链级预算（H18） | 预算内放行 | `CHAIN_BUDGET/5002` 用例 | PASS |
| 次数上限（D9/D29） | 阈值内计数 | `turnTotalGuard`、`resourceGuardBlocksFifthCall` | PASS（终态与任务书冲突 → D29） |
| 终态封闭（H4） | — | 新增 `d01`/`d02`（7 值 + 位序 + 末位常量在册） | PASS（本代补齐；此前**无机器锁**） |
| 三态开关（H12） | enabled=true 放行 | disabled 态 fail-closed 用例 + `DISABLED` 被 3 个测试类引用 | PASS |
| 注入防御（H22） | — | `Z5InjectionDefenseTest` | PASS |

## 诚实边界

- 以上全部为**单元 / 静态层**证据。本仓 **0 个 `@SpringBootTest`**，故 `ToolGuardConfigurer`
  的 Bean 装配、`@Value` 占位符的实际解析行为、链级闸的运行时接线均**未经启动验证**。
  编译通过 ≠ 功能正确，测试通过 ≠ 运行时接线正确。
- 已专项复核「Mockito 空返回制造假绿」风险：守卫类断言针对**终态码与载荷串**，
  非仅断言不抛异常。
- 本件首版曾因日志正则**捕获组索引取错**（5 组结构误取 `Groups[6]`，得 `$null`）而落出一张空表，
  已修正并在此留痕——空表若未回读即交付，便是「以格式冒充内容」。
