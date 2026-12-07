# FI-RETRY-SIDEEFFECT　副作用闸（KP42，本代最高价值项）

判定：**PASS（含判据冲突登记）**　执行轮次：R17 / R18

## 1. 本代唯一代码增量

`ToolExecutionService:884` 的重试判据由「只判结果码」改为「结果码 ∧ 副作用策略」合取：

```java
if (outcomeOf.apply(exec) == ToolOutcome.BACKEND_FAIL && retrySafe(sideEffect)) {
```

`retrySafe` 依 `RETRY_SAFE_SIDE_EFFECTS = Set.of("NONE","DRAFT_ONLY")` 判定（包私有常量，L46 附近），**缺省拒绝**：不在集合内一律不可重试。`sideEffect` 由六个执行点的 `meta.sideEffect()` 下传（调用点 L425/498/589/674/756/846）。

## 2. 双面反证（单变量拨动）

在册六工具的 `sideEffect` 只有 `NONE` / `DRAFT_ONLY` 两种且**都在白名单内**——只跑公开入口，加闸前后断言完全相同，即假绿。故本件用反射面把 `sideEffect` 当自变量单独拨动（`RP-09..RP-13`），其余入参一律不动：

| `sideEffect` | 白名单 | 期望 attempts | 实测用例 | 结果 |
|---|---|---|---|---|
| `"NONE"` | ✅ | 2 | `RP-09`（反射）/`RP-16`/`RP-17`（行为面） | 两枪 ✅ |
| `"DRAFT_ONLY"` | ✅ | 2 | `RP-03`/`RP-10`/`RP-18` | 两枪 ✅ |
| `"UNKNOWN"` | ❌ | 1 | `RP-04`/`RP-11` | 一枪 ✅ |
| `null` | ❌ | 1 | `RP-05`/`RP-12` | 一枪 ✅ |
| `""` / `"none"` / `"NONE "` | ❌ | 1 | `RP-06` | 一枪 ✅ |
| 结果码为 `SUCCESS` | — | 1 | `RP-13` | 合取另一支未被绕过 ✅ |

**「白名单外新增非 NONE 值须令本测转红」的落实方式**：`RP-11`/`RP-12` 锁「白名单外 ⇒ 一枪」，`RG-03` 锁白名单形态（显式常量集合、缺省拒绝方向），`RP-07` 锁在册集合 ⊆ 白名单的完备性。三者合起来使「把某个有写库副作用的新值加进白名单」这一动作必然至少在一条用例上留下红。

## 3. 必须登记的判据冲突（任务书内部）

任务书 §4 KP42 原文写「`sideEffect=DRAFT_ONLY ⇒ attempts==1`」，而 §11 开放问题 **Q1 的建议 A**（T6 的 `DRAFT_ONLY` 入白名单）必然推出「`DRAFT_ONLY ⇒ attempts==2`」。二者互斥，不可能同时满足。

处置依据与结果：

1. 用户在 2026-12-07 本轮明确接受 **Q1 = A**，且 A-24（加闸）已授权，属 L2 需求驱动项；
2. 入册理由不是注释而是**库侧唯一约束**——`one_ticket_draft.uk_draft_key` 实测在册（见 `fi-duplicate-response.md` §2），故重复重试不会累加行数；
3. 因此本代按 **`DRAFT_ONLY ⇒ attempts==2`** 落地，并在 `KP42` 判定表中记为「按裁决后口径 PASS」，同时把「任务书 §4 判据原文与 §11 Q1 建议 A 自相矛盾」登记为文档缺陷（状态件 §7），提请下代改判任务书措辞而非改代码。

行为代价：**零变更**。`RP-18` 证 T6 在加闸后仍重试一枪，与 H43 落地前逐要素相同；R02→R03→R18 的迁移基线 512→512→617 全绿亦佐证无回归。

## 4. 观测真值（`tool-call-d53-retry-sideeffect.jsonl`，traceId `trace-fi-arch-2`）

```
toolName = query_spare_part    outcome = SUCCESS   errorCode = null
attempt = 2                    retryCount = 1      durationMs = 1
deadlineMs = 8000              resultBytes = 26    resultCount = 1
argKeys = ["partKeyword"]      argsDigest = ca8d04f56032
dataOrigin = MISSING           dataSource = corpus
```

注入：T4 首枪 `BACKEND_FAIL`、次枪 `SUCCESS`，`dataSource="corpus"` 由执行体给出（覆写位 L505/L681）——`attempt=2` 与 `retryCount=1` 同时在场，是「第二枪真发生且被如实记账」的直接证据。

## 5. 指针

`r01\fi-retry-sideeffect.json`（结构化载荷）；用例 `RP-02..RP-13 / RP-15..RP-18 / RG-01..RG-04 / FI-02 / FI-12 / CTS-05`；代码 `ToolExecutionService:874-907`、`retrySafe` 定义处；库侧 `probe\h39-kp44-reconcile-transcript.txt`。
