# 链级墙钟事件追踪（D50 R01 / H18）

数据源：`docs/evidence/D50/r01/chain/chain-events.jsonl`（791B / 3 事件，`traceId=trace-z4-chain`）。
本件为 §9.2 指定的 **D50 级** `chain/` 目录落件；`r01/chain/` 下的 jsonl 是原始事件流，
两者不互为覆盖。目录仅含本件与既有事件流的引用，**未预建空目录充数**。

## 事件序列复原

| 序 | event | 关键字段（原文取值） | 墙钟含义 |
|---|---|---|---|
| 1 | `MODEL_CALL` | `round=1 mode=MOCK_PORT decision=TOOL_CALL toolName=search_fault_manual` | 模型侧第 1 轮，决定调 T2 |
| 2 | `TOOL_CALL` | `riskLevel=R1 outcome=SUCCESS durationMs=1 deadlineMs=5000 attempt=1 resultBytes=1140 resultCount=3 dataSource=corpus argKeys=["query","topK"]` | 工具侧第 1 枪，耗时 1ms |
| 3 | `MODEL_CALL` | `round=2 decision=FINAL contentChars=49` | 模型侧收口 |

## 预算判定（逐笔累计，链级上限 29000）

```
起始剩余 29000
① T2(search_fault_manual)  用 1ms  → 剩余 28999  （单工具 deadline 5000 亦未触及）
链级未触发 CHAIN_BUDGET；单工具未触发 TIMEOUT。
```

`attempt=1` 且无 `retryCount` 字段值——与冻结语义一致：`retryOnReadTimeout=false`，
成功路径不产生重试枪。

## 口径边界（防过度解读）

- 本事件流来自**测试夹具**（`mode=MOCK_PORT`），durationMs=1 是 mock 桩耗时，
  **不代表**真实后端延迟；因此它证明的是「预算累计与事件字段接线正确」，
  不证明「真实耗时下的预算充足」。后者属 SQL/启动层，见 `probe/kp14-datasource-route.md`。
- 该 trace 只覆盖单工具一次调用；`3 x R2(8000) + 1 x R1(5000) = 29000` 的最坏组合是
  **推导口径**（见 `limit-chain.md`），非本件实测。
- `argKeys=["query","topK"]` 为入参键名忠实记录（不含值，防敏感入参进证据件）。
