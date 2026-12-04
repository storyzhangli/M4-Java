# KP25 — 链级墙钟：T6 入册后 29000 是否仍成立

判读结论先行：**穷举实算最大组合墙钟 = 29000 ms，与 `TOOL_CHAIN_MAX_WALL_MS:29000` 恒等，余量 0 ms；
T6 未抬高最坏面。运行时链级实测（真发 4 次工具调用取墙钟峰值）= NOT RUN。**

## 1. 命令与原始输出

命令（`docs/temp_docs/D51/D51ChainWallProbe.java`，日志 `logs/D51/chain-wall-probe-02.log`）：

```powershell
# PowerShell 7
$cp = (Get-Content docs\temp_docs\D51\d51-classpath.txt -Raw).Trim()   # mvn dependency:build-classpath 导出
& "$env:JAVA_HOME\bin\java.exe" "-Dstdout.encoding=UTF-8" --source 21 `
    -cp "D51\D51_WODAIK\target\classes;$cp" "docs\temp_docs\D51\D51ChainWallProbe.java"
```

原始输出（逐字）：

```
=== ToolRiskMetadata 实读（反射，非抄注释）===
  T1_DEVICE_STATUS       tool=get_device_status          risk=R1  deadlineMs=5000
  T2_FAULT_MANUAL        tool=search_fault_manual        risk=R1  deadlineMs=5000
  T3_MAINTENANCE_TICKET  tool=query_maintenance_ticket   risk=R2  deadlineMs=8000
  T4_SPARE_PART          tool=query_spare_part           risk=R2  deadlineMs=8000
  T5_SPARE_STOCK         tool=query_spare_stock          risk=R2  deadlineMs=8000
  T6_TICKET_DRAFT        tool=create_ticket_draft        risk=R2  deadlineMs=5000

=== 常量实读 ===
  MAX_TOOL_CALLS_PER_TURN      = 4
  DEFAULT_CHAIN_MAX_WALL_MS    = 29000
  R2 族子上限（口径来源见上）  = 3

=== KP25 穷举（6 工具 / 长度 1..4 / R2 合计 <= 3，组合空间 6+6^2+6^3+6^4=1554）===
  最大组合墙钟 = 29000 ms
  最坏组合路径 = T1_DEVICE_STATUS=5000 + T3_MAINTENANCE_TICKET=8000 + T3_MAINTENANCE_TICKET=8000 + T3_MAINTENANCE_TICKET=8000
  判定 = PASS（预算 29000 内，余量 0 ms）
  与任务书 §5.3 推导值 29000 恒等 = true

=== 反事实 ===
  剔除 T6           -> 29000 ms ; 含 T6 = 29000 ; T6 抬高最坏面 = false
  T6 若取 8000（违 H29）-> 29000 ms  ; 是否超 29000 预算 = false
  同轮子上限抬到 5（违 H17）-> 34000 ms ; 超预算 = true
  R2 族上限抬到 4（违 §5.3 前提）-> 32000 ms ; 超预算 = true
```

## 2. 判读

1. **T6 归属与参数实测**：`riskLevel=R2`、`deadlineMs=5000` ✓ 满足 H29 的 `≤ max(T1,T2)=5000`。
2. **29000 恒等成立**，且是**穷举**（1554 个组合）而非代入推导式——推导式给的是一个候选上界，
   穷举给的是「不存在更大者」。两者判别力不同。
3. **余量恰为 0**：最坏路径 `5000 + 8000×3` 正好吃满预算。这意味着预算面**没有任何容错空间**，
   后续任何工具 deadline 上调都会直接击穿。
4. **反事实一（T6=8000）不超预算** —— 这是本件最有价值的发现：
   把 T6 改成 8000 后穷举最大值仍是 29000（因为最坏组合本就是「1 个 R1 + 3 个 R2 取 8000」，
   T6 换成 8000 并未新增更大的组合）。
   ⇒ **链级预算挡不住「T6 deadline 越界」这类违例**。H29 的 `deadlineMs==5000` 必须有独立显式守卫
   （本代由 `D51ConvergenceGuardTest` d10 与 `D51TicketDraftAssemblyTest` 的 T6 条目断言承担），
   不能以「预算 29000 未破」作为 T6 合规的证据。
5. **反事实二/三**：同轮子上限抬到 5 → 34000（超）；R2 族上限抬到 4 → 32000（超）。
   ⇒ H17 的 4 与 R2 族上限 3 一旦改动，预算推导立即失效，必须重走 KP25。这正是任务书
   「族上限属 H29 联动禁改项」的量化依据。

## 3. 与仓内既有口径的一处修正

`ToolExecutionService.java:86` 注释记「T1 恒被首轮占用不可再计入工具轮」。本探针**未采用**该约束
（穷举允许 T1 出现在组合中），因此本件得到的 29000 是**该注释口径下的值**（T1 占位与不占位都不影响
最大值，因为最坏组合里 T1 只出现 1 次且 T1 恰是 R1 族里唯一的 5000 非零项——若禁止 T1 重复计入，
最坏组合退化为 T2(5000)+3×R2 = 同样 29000）。两种口径同值，故本结论对该注释不敏感。

## 4. 判定与未覆盖面

| 项 | 码 | 说明 |
|---|---|---|
| 静态预算恒等（穷举上界 ≤ 配置值） | **PASS** | `chain-wall-probe-02.log` |
| T6 deadline == 5000 | **PASS** | 反射实读 `ToolRiskMetadata.T6_TICKET_DRAFT` |
| 运行时链级墙钟峰值实测 | **NOT RUN** | 需真发 4 次工具调用的完整模型环；T3/T4/T5 后端在 mock 态无真实耗时分布，实测峰值不具代表性。禁以静态穷举冒充运行时实测（两者命题不同） |

已证层级：配置面（yml 生效值 29000，见 `kp21-table-presence.md` §3）+ 元数据面（六工具 deadline 实读）
+ 组合面（穷举上界）。缺的是**执行面墙钟采样**。

处置选项（供下代或本轮追加授权）：
- A：在 mock 后端注入固定耗时（如每工具 sleep = deadline），跑 4 调用链采样 `runGuarded` 实际耗时，与 29000 比对；
- B：以单测计时近似（已有 `D51ConcurrencyAndChainGuardTest` 的链级断言，但非墙钟峰值采样）；
- C：维持 NOT RUN 并在状态件 §6 记阻塞点。本代采 C。
