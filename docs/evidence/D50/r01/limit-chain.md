# 上限三：链级墙钟预算（H18，D50 R01）

## 真值源

| 项 | 实测 |
|---|---|
| 常量 | `ToolExecutionService.DEFAULT_CHAIN_MAX_WALL_MS`，声明位 **L93** |
| 运行态字段 | `private volatile long chainWallBudgetMs`（由 `applyGuardConfig` 注入） |
| 配置键 | `app.tool.chain.max-wall-ms`，环境变量 `TOOL_CHAIN_MAX_WALL_MS`，缺省 **29000** |
| 绑定方式 | `ToolGuardConfigurer` L38 `@Value("${app.tool.chain.max-wall-ms}")`——**无缺省**，删键即启动失败（刻意 fail-fast） |
| 裁决位置 | `execute()` **L311–321** |
| 终态 | `TIMEOUT` + `"5002"` + `{"error":"CHAIN_BUDGET","code":"5002"}`（L316–317） |

## 29000 的推导链（`application.yml` L268–270 原文口径）

```
totalDeadline        = 60000   (D45 冻结)
modelTurnReservedMs  = 30000   (D45 冻结)
可用 = 60000 - 30000 = 30000
可达最坏组合 = 3 x R2(8000) + 1 x R1(5000) = 29000
对 totalDeadline 余量 = 60000 - 29000 = 31000（含模型侧 30000，净余 1000）
```

推导隐含前提：同回合最多 4 次调用（受上限一约束）。若单独放大次数上限，最坏组合变为
5 x R2(8000)=40000 > 29000，`CHAIN_BUDGET` 必然抢占——两上限须**联动评估**，见 `D50-02 §15`。

## `≤0` 语义（易误读，显式登记）

`max-wall-ms=0` 或负值 = **链级闸不启用**（保持上一代行为恒等），**不是**「预算 0 全拒」。
该语义在 `application.yml` L271 注释与 `DEFAULT_CHAIN_MAX_WALL_MS` 注记中双处声明。

## 剩余量计算位点

链级剩余量在 `execute()` 计算后经 `deadline` 形参下传各支路，支路侧统一经
`deadlineOf(deadline, meta)` 解析——本代把该三元式由 **2 处收敛到 1 处**（`D50-02 §12.1`），
机器锁 `D50ConvergenceGuardTest#d04`。

## 追踪证据

事件级追踪见 `docs/evidence/D50/chain/chain-budget-trace.md`（由 `r01/chain/chain-events.jsonl` 复原）。
