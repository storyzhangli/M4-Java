# D53 R02 三口径计数对账（终态）

统计日期 2026-12-07。数据源为 R31 终轮全量日志与源码逐行扫描，脚本 docs\temp_docs\D53\D53-r02-reconcile.ps1。

| 口径 | 方法 | 数值 | 与口径1差值 |
|---|---|---|---|
| 口径1 mvn 汇总 | `[INFO] Tests run:` 末行 | 621 / F0 / E0 / Skipped0 | — |
| 口径2 surefire 逐类求和 | 74 个测试类逐行求和 | 621 / F0 / E0 / S0 | 0 |
| 口径3 源码 @Test 计数 | 74 个 *Test.java 的 `@Test` 注解 | 621 | 0 |

文件口径：`*Test.java` = 74 个测试类；`src\test\java` 下 `.java` 合计 75 个（74 测试类 + 1 支撑类 `ToolTestSupport.java`）。

本代增量恒等式：512（R02 迁移基线，= D52 全量） + 109（本代六类） = **621**，与实跑一致。

六类拆分（R02 终态）：DG 20 + RP 24 + LB 17 + **FI 18** + RG 20 + CTS 10 = 109。
其中 FI 由 R01 的 17 增至 18（新增 `FI-18`，补 H48④ 停机 WARN 支，同时抓出 D96）。

轮次账（R02 轮新增）：

| 轮次 | 命令要点 | 结果 | 日志 |
|---|---|---|---|
| R26 | 全量（连跑复验，无残留核查） | 620/0F/0E/0S · SUCCESS · 52.223s | mvn-test-R26-full-rerun.log |
| R27 | 全量 + `-Dsurefire.runOrder=random` | **620/1F**/0E/0S · FAILURE · 51.739s（红点 FI-06 :233 peak 3≠4） | mvn-test-R27-full-randomorder.log |
| R28 | 单类 FI（D95 修复后） | 18/1F（FI-18 首跑红，转为 D96 取证轮） | mvn-test-R28-fi-gatefix.log |
| R28d | 单测 FI-18（带自记窗口） | 1/1F · CancellationException / drain 空队列 → 定档 D96 | mvn-test-R28d-fi18-trace.log |
| R28e | 单测 FI-18（D96 修复后） | **1/0F** · SUCCESS · 4.176s（等满 2s 并落 1 条 WARN） | mvn-test-R28e-fi18.log |
| R29 | 全量（注释校正前） | 621/0F/0E/0S · SUCCESS · 01:34 | mvn-test-R29-full-after-gatefix.log |
| R30 | 全量 + random 类序 | 621/0F/0E/0S · SUCCESS · 56.293s | mvn-test-R30-full-randomorder2.log |
| **R31** | **全量（终态权威）** | **621/0F/0E/0Skipped · BUILD SUCCESS · 01:34** | mvn-test-R31-full-final.log |
| **R32** | **全量 + random 类序（终态权威）** | **621/0F/0E/0Skipped · BUILD SUCCESS · 54.633s** | mvn-test-R32-full-randomorder-final.log |

R01 轮的 620 口径（R25）自本件起作废，仅作历史留痕保留，不再作为引用基准。
