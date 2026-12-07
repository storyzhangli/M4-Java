# FI-OFFLINE　后端不可达 / 离线支（KP41）

判定：**PASS**　执行轮次：R18（全量 617/0F/0E/0Skipped，`mvn-test-R18-full-617.log`）

## 1. 注入构造

离线在本仓有三条互不等价的实现支路，必须分开取证（混为一谈即假绿）：

| 支路 | 代码落点 | 构造手法 | 是否过并发闸 |
|---|---|---|---|
| A　未注册工具名 | `ToolExecutionService:303-310` | 以 `"no.such.tool"` 调 `execute` | **否**——短路返回，执行器与闸均未被触碰 |
| B　执行体抛异常 | `ToolExecutionService:902-906` | `when(spareStockTool.search(..)).thenThrow(new IllegalStateException("注入：库存源不可达"))` | 是（`submit` 内任务抛 → `ExecutionException` 解包重抛 → 被本 catch 收） |
| C　执行体返回 BACKEND_FAIL | `ToolExecutionService:884` | `thenReturn(failTicket(), failTicket())` 双枪皆失败 | 是 |

A 与 B 的差别在 attempts：A/B 均为 **1**，C 在白名单内为 **2**。这是 H43 加闸后仍需区分「失败如何产生」的原因——异常支根本不进重试判定。

## 2. 观测真值

用例：**FI-01 / FI-10 / RP-19 / RP-20 / CTS-05**。

- A 支：`RP-19` 断言 `attempts == 1` 且执行体调用次数为 **0**（替身 `verifyNoInteractions`）；终态 `BACKEND_FAIL` + `5000` + 载荷 `{"error":"UNKNOWN_OR_UNIMPLEMENTED_TOOL","code":"5000"}`（`TES:305-306` 原文），**该支不写任何日志**——`FI-15` 以 `assertEquals(0, events.list.size())` 锁住这一事实，故 A 支的指纹第四维只能取载荷关键字。
- B 支：`RP-20` 断言异常支**一枪即止**——`attempts == 1`，与 C 支的 `attempts == 2` 构成同名（都落 5000 族）不同数（重试次数不同）的对照。日志面实测（`FI-15` 用 Logback `ListAppender` 真捕，非源码目视）：

```
工具执行未预期异常 tool=query_spare_stock :: java.lang.IllegalStateException
```

  且该措辞在全用例内**恰好出现 1 次**——「未预期异常不吞、WARN 含根因类名」由断言保证，不再依赖读代码。
- 审计面样例 `audit-samples\tool-call-d53-offline.jsonl`（`FI-12` 现场产，traceId `trace-fi-arch-3`）逐字段实测：

```
toolName = query_spare_stock      outcome = BACKEND_FAIL   errorCode = 5000
attempt = 1                       retryCount = null        durationMs = 2
deadlineMs = 8000                 resultBytes = 81         resultCount = null
argKeys = ["partCode"]            argsDigest = 8959bf6ad7e1
dataOrigin = AVAILABLE            dataSource = mysql:one_spare_stock
```

## 3. 审计面的既有语义（不是本代缺陷，但必须写明）

`dataOrigin = AVAILABLE` 与 `dataSource = mysql:one_spare_stock` 出现在一条**失败**记录上，原因是 `audit()` 的取值口径（L979、L981）：

- `dataOrigin` 恒取 `meta.dataOrigin()`——即 D45 冻结 catalog 的**声明值**，与本次调用成败无关；
- `dataSource` 取 `dataSourceOverride`，异常支下 override 为 `null`，故回落 `meta.dataSource()`（同为声明值）。

该语义源自 D45 契约原文（`ToolExecutionService:519-520` 注释亦明示「注册值，无覆写路」），**本代未改亦无权改**（改它＝改冻结审计语义，L1 熔断面）。

工程后果须进使用文档：**判「本次是否真取了数」只能用 `outcome` + `errorCode` + `resultCount`/`resultBytes`，禁用 `dataOrigin`/`dataSource`**。样例里 `resultBytes = 81` 是守卫载荷 `{"error":"BACKEND_FAIL","code":"5000","message":"系统繁忙，请稍后重试"}` 的 UTF-8 字节数（现算 81B，与记录值逐位吻合），**不是数据体字节数**。

## 3b. 与其余四支的指纹区分（H49，实测自 `r01\audit-samples\d53-fi-fingerprint.json`）

| 故障支 | 四元组实测值 |
|---|---|
| 离线（未注册名） | `BACKEND_FAIL\|5000\|1\|UNKNOWN_OR_UNIMPLEMENTED_TOOL` |
| 异常（执行体抛出） | `BACKEND_FAIL\|5000\|1\|系统繁忙` |
| 重复响应 | `BACKEND_FAIL\|5000\|2\|BACKEND_FAIL` |
| 超时 | `TIMEOUT\|5002\|1\|TIMEOUT` |
| 链级耗尽 | `TIMEOUT\|5002\|1\|CHAIN_BUDGET` |
| 限流 | `DENIED\|4030\|1\|CONCURRENCY_GUARD` |

六支两两不同由 `FI-15` 断言（`assertEquals(6, new LinkedHashSet<>(fp.values()).size())`）。须注意「离线」与「异常」在 `outcome/errorCode/attempts` 三维上**完全相同**，只有第四维（载荷关键字 / WARN 措辞）能区分——这正是 H49 要求第四维的原因，也是本件 §1 把 A/B 两支分列的理由。

## 4. 指针

- 用例源：`D53FaultInjectionTest#FI-01/FI-10/FI-12/FI-15`、`D53RetryPolicyTest#RP-19/RP-20`、`D53ResilienceContextSliceTest#CTS-05`
- 原始载荷：`r01\audit-samples\tool-call-d53-offline.jsonl`、`r01\audit-samples\d53-fi-arch-thrown.json`、`r01\audit-samples\d53-fi-fingerprint.json`
- 日志捕获取证方式：Logback `ListAppender` 挂到 `ToolExecutionService`  logger，用例结束即 `detachAppender`（不留全局污染）
- 代码：`ToolExecutionService:303-310`（A 支，无日志）、`:902-906`（B 支）、`:979`、`:981`（审计取值）
