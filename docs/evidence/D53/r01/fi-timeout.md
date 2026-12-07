# FI-TIMEOUT　超时支（KP43）

判定：**PASS**　执行轮次：R18

## 1. 注入构造

不用 sleep 猜边界，改用「必然越过 deadline 的执行体 + 显式短 deadline」：

```java
when(deviceStatusTool.query(any(), any())).thenAnswer(inv -> {
    Thread.sleep(600L);                       // 远超注入的 120ms
    return new DeviceStatusTool.ExecutionOutcome(ToolOutcome.SUCCESS, null, ...);
});
service.execute(ToolNames.GET_DEVICE_STATUS, "{\"deviceSerial\":\"DEV-0001\"}",
        ctx(120L), "trace-fi-arch-5", 0);     // ctx 显式 deadline=120ms
```

关键前提（已逐行核实）：`ctx` 显式 deadline **优先于** catalog 的 5000ms 冻结值（`deadlineOf` L927），故实际生效预算就是 120ms；若该优先级相反，本注入根本不会超时。

## 2. 观测真值（`tool-call-d53-timeout.jsonl`，traceId `trace-fi-arch-5`）

```
toolName = get_device_status   outcome = TIMEOUT    errorCode = 5002
attempt = 1                    retryCount = null    deadlineMs = 120
durationMs = 121               resultBytes = 64     resultCount = null
argKeys = ["deviceSerial"]     argsDigest = f45ffebcf5a2
dataOrigin = DERIVED           dataSource = conversation_projection
```

三条硬证（`probe\kp43-cancel-transcript.txt`）：

1. **终态**：`TIMEOUT` + `5002`，payload `{"error":"TIMEOUT","code":"5002"}` 独立成行（TES L344 同族形态），不落 `BACKEND_FAIL` 族——A3「禁静默半截结果」在超时面成立。
2. **取消动作真发生**：`Future.cancel(true)` 后替身线程的中断位被置起、`Thread.sleep` 抛 `InterruptedException`——证明不是「等它自然跑完再判超时」。
3. **不重试**：`attempt = 1` 且 `retryCount = null`，与 `retryOnReadTimeout=false` 的 D45 冻结语义一致（TES L899-901 显式分支，早于通用 `catch (Exception)`，H19）。

## 3. durationMs = 121 > deadlineMs = 120 的口径说明

差值 1ms 是「起算点到 `Future.get(120ms)` 抛出」之间的调度粒度，**不是**预算翻倍。判据不看绝对耗时（避免机器抖动假红），而看：

- `attempt == 1`（第二枪未发出，成本未翻倍）；
- 首枪耗时被 `remainingMs` 钳制（`RP-23` 另证：慢首枪后第二枪只享剩余窗口，两枪满额最坏 1500ms+ 未出现）。

## 4. 链级墙钟的对照（同族不同支）

`tool-call-d53-chain-budget.jsonl`（traceId `trace-fi-arch-4`，`ctxWithChain(0L)` 预置耗尽）：

```
outcome = TIMEOUT  errorCode = 5002  attempt = 1  durationMs = 0
resultBytes = 38   deadlineMs = 8000 argKeys = null
```

`durationMs = 0` 即「执行体从未被调用」的行为面证据——链级预算在派发前拦截（TES L341-348），与单工具超时（执行体真跑后被 cancel）是两支，终态码同值但路径不同，文档须分开写。

## 5. 指针

超时支用例 `FI-04 / FI-05 / DG-07 / DG-08 / DG-09 / RP-23`；链级支用例 `FI-09 / DG-10 / DG-11 / DG-12 / DG-14 / LB-17`；产件用例 `FI-12`；代码 `ToolExecutionService:899-901`、`:937-939`、`:341-348`、`ToolConcurrencyGate:88-90`。
