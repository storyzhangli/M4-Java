# 上限一：回合内工具调用次数（D50 R01）

## 真值源与裁决面

| 项 | 实测 |
|---|---|
| 常量 | `ToolExecutionService.MAX_TOOL_CALLS_PER_TURN = 4`，声明位 **L53** |
| 配置化 | **否**——无 `app.tool.*` 键、无环境变量覆盖（本代现状，非建议） |
| 裁决位置 | `execute()` 统一裁决面 **L292** 区（次数超限分支） |
| 终态（实现） | `BACKEND_FAIL` + `"5002"` + `RESOURCE_GUARD` 载荷 |
| 终态（任务书 §8.3 L310） | `DENIED` + {4030 或 5030} + `RESOURCE_GUARD` |

## 冲突与裁决请求（D29）

任务书与实现不一致，且实现侧被**两个既有用例双锁**：

- `T3BoundaryTest#turnTotalGuard`
- `X5ExecutionFailureTest#resourceGuardBlocksFifthCall`

H21（行为等价）优先于文档措辞，故本代**未改代码**，按 L0 结论真实性规则登记为
**D29：任务书须修订**，待用户在「改代码」与「改任务书」之间裁决。禁止把 `BACKEND_FAIL`
与 `DENIED` 互相洗白，也禁止为凑文档而改测试。

## 族子上限（D9 派生）

同回合另有族内上限：T3+T4+T5（同属 R2 族）合计 ≥3 即 `RESOURCE_GUARD/5002`，
第 6 参 `sameToolCalls` 承载；支路内裁决见 L507/L591/L673 三处。预算推导口径见
`D50-02 §7`（KP15）。
