# `ToolOutcome` 恒 7 值不变量（D50 R01）

## 结论

**成立**，且自本代起**有机器锁**。

`com.zl.d50.tool.ToolOutcome`（18 行，常量声明在 L11–17）逐字位序：

```
SUCCESS, EMPTY, DENIED, TIMEOUT, INVALID_ARGS, BACKEND_FAIL, DISABLED
```

跨代一致性（`D46`/`D47`/`D48`/`D49`/`D50` 五份 `ToolOutcome.java` 实测）：**全部 7 值**，
无扩值、无重排。H4 的「禁扩值」约束满足。

## 取证过程中的两次自身错误（如实登记，勿删）

1. **我首版扫描把它误判为 6 值**，并险些以「任务书 H4 与实际代码冲突」的名义落件。
   根因是正则 `^\s{4}([A-Z][A-Z_0-9]+)\s*(?:\(|,|;)` **漏掉末位枚举常量**——`DISABLED`
   之后直接跟类体右括号 `}`，无 `(`/`,`/`;` 分隔符。补 `\}` 分支后得 7 值。
   教训：任务书与记忆均无误，**是扫描自身有缺陷**。枚举类判定应以运行时
   `values()` 为权威，文本正则仅作辅证。
2. 交接档案称「恒 7 值」当时**无任何测试引用 `ToolOutcome.values()`**（实测 **0 处**），
   即该不变量此前完全靠人工复核，属**无锁断言**。引用 `DISABLED` 的测试有 3 个类，
   但都不校验数量与位序。

## 本代补齐

`D50ConvergenceGuardTest`：

- `d01_toolOutcomeIsClosedAtExactlySevenValues`——断言 `values().length == 7` 且
  `List.of(...)` 逐位等值（数量 + 位序双重锁定）；
- `d02_everyOutcomeNameRoundTripsIncludingLastConstant`——每个名字 `valueOf` 往返恒等，
  并显式断言末位 `DISABLED` 在册。

## 与终态码的映射关系（防混淆）

`ToolOutcome` 是**终态枚举**，错误码是**其上的字符串字段**，两者不可互洗：
`TIMEOUT` 对应 `5002` 族、`INVALID_ARGS` 对应 `4001`、`DENIED` 对应 `denyCode`（4030/5030 系）、
`BACKEND_FAIL` 对应 `5000`（未预期）或 `5002`（`RESOURCE_GUARD`，见 D29）。
枚举扩值属 L1 硬熔断；新增错误码进权限矩阵亦属 L1。
