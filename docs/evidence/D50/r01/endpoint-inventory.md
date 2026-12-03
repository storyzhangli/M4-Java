# KP1 端点台账（D50 R01）

口径（与 `endpoint-inventory.tsv` 头部三行注释一致，逐字沿用）：端点数=方法级映射（位于首个 class 声明之后的
`*Mapping`）；类级 `@RequestMapping` 单列，**不计入端点数**。数据源为静态扫描
`D50/D50_TSAID/src/main/java/com/zl/d50/controller/**`，非运行时反射枚举。

## 实测汇总

| 项 | 值 |
|---|---|
| 数据行（不含 `#` 注释头与空行） | 77 |
| 涉及源文件（唯一） | 20 |
| 类级 `@RequestMapping` | 20 |
| **方法级端点数** | **57** |
| 邻近 12 行内含 admin 判定的方法级端点 | 5 |

## 与 D45 冻结基准的关系

D45 的端点恒等基准见 `docs/evidence/D45/probe/kp1-endpoint-scan.txt`（2052B）。本件与
`endpoint-inventory.tsv`（85 行文件 = 3 行 `#` 口径注释 + 5 行空行 + 77 条数据行）同源，`.md` 为任务书 §9.2 指定件名的落件形态，
`.tsv` 为机器可读留痕，两者并存不互为覆盖。

## 口径边界（防误读）

- 「admin 邻近」是**启发式**（注解后 12 行内出现 admin/角色判定字样），不等于鉴权覆盖证明；
  权限矩阵的权威证据是 `permission-matrix-t4t5-replay.csv` 与 `verify/x3-*.json`。
- 本件不含 `@Tool` 注解式工具入口（工具面台账见 `tool-registry-inventory.md`）。
