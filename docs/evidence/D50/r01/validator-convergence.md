# H15 校验分派收敛（D50 R01）

## 收敛前实测（扫描口径：全仓 `src/main/java` + `src/test/java`，含定义处，按 Matches 计数）

| 具名方法 | 全仓命中 | 分布文件数 |
|---|---|---|
| `validateDeviceStatusInput` | 8 | 4 |
| `validateFaultManualInput` | 12 | 4 |
| `validateMaintenanceTicketInput` | 11 | 4 |
| `validateSparePartInput` | 6 | 4 |
| `validateSpareStockInput` | 8 | 4 |
| **合计** | **45** | — |

每个校验名都出现在 4 个文件里（定义、调用、测试引用、登记表），即「同一事实多处书写」形态，
任一处改动其余静默脱节——这是 H15 的缺陷实体。

## 收敛后

`ToolInputValidator`（8858B / 182 行）改为**登记表分派**：键=工具名，值=校验闭包；调用侧经
`ToolDescriptor.validator` 间接寻址。**保留具名薄委托**（不删 `validateXxxInput` 方法名）的
依据正是上表 45 处命中——其中测试侧引用属既有资产，删名即触 L1「既有资产改名」硬熔断。

## 口径声明

- 计数为**出现次数**而非行数（同一行多次调用会被 `Matches.Count` 正确计入）。
- 单一正则命中 0 **不得**断言「零残留」：本代实测同类形态须多形态并扫（`${ ` 内空格、
  全角括号后空格、标识符被切断、空括号等）。

## 机器锁

`D50ConvergenceGuardTest#d08`（名集同源）、`D50SchemaDescriptorGuardTest`（30 件，H15/H16 交叉一致）
共同覆盖；校验语义的负向证据见 `negative-gate-report.md`。
