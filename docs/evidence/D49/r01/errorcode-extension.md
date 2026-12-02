# D49-R01 错误码扩展件（errorcode-extension，D15 唯一新增码）

## 1. 新增位

- ResultCode 枚举新增 **5030 DATA_SOURCE_UNAVAILABLE**（@Getter Integer 形态与既有一致）。
- 既有码面保持：200 / 4001 / 5001 / 5002 / 5000；4030=AccessProperties.denyCode（不在 ResultCode，身份域独立）——本轮零触碰。
- ToolOutcome 七值冻结（SUCCESS/EMPTY/DENIED/TIMEOUT/INVALID_ARGS/BACKEND_FAIL/DISABLED）：第 8 值禁扩硬闸未触发（预算账本 hardGateHits=0）。

## 2. 5030 消费面（唯一）

- SpareStockTool：DataAccessException catch → BACKEND_FAIL + errorCode=5030（S-08 用例与 5000 分辨断言：TES 未知异常臂仍 5000，数据源不可用臂 5030）。
- 审计：TOOL_CALL 事件 errorCode 字段实录 5030（样例见 audit-samples\），dataOrigin=AVAILABLE→源故障时如实标注。

## 3. 禁入域（矩阵/判定）

- 权限矩阵 144 格 csv 全件零 5030（Y-02 逐行断言）——5030 属数据源故障域，不属 ALLOW/DENIED 判定域（H9-②）。
- MaintenanceTicketTool（T3 执行体）源零 5030（NEG-09 断言）——T5 专属码不外溢。
- ToolReasonCode 12 值未扩（新鲜度无新码：STALE 走视图字段 isStale + TOOL_OK 不加码）。

## 4. 唯一性自证

- D49ContractTest#errorCodeUnique：5030 在册 + ResultCode.values() 全枚举重码检测=0（避让证明）。
