# 封闭面与禁词扫描（probe/kp67-scan）

对应任务书 §4 **KP67**（H59/H64，H64 属 L0）四项判据：**ToolOutcome 7 值、`TicketDraftStatus` 3 值、端点仍 59、三禁词命中 0**。
本文件是「扫描留痕」，机器锁在 `D54CatalogGuardTest`（CAT-02/08/09）与 `D53` 前代守卫件；**扫描与断言分离**，任一侧漂移另一侧可报警。

## 1. 四项判据的现算结果

| # | 判据 | 尺子 | 现算值 | 机器锁 | 判定 |
|---|---|---|---|---|---|
| 1 | `ToolOutcome` 封闭七值 | 反射 `ToolOutcome.class.getEnumConstants()`（**不用文本正则**） | **7**：`SUCCESS, EMPTY, DENIED, TIMEOUT, INVALID_ARGS, BACKEND_FAIL, DISABLED` | `CAT-09` | PASS |
| 2 | `TicketDraftStatus` 三值 | 枚举声明面逐行 + 值集比对 | **3**：`PENDING_APPROVAL, APPROVED, REJECTED` | 前代 H35 系锚（本代复扫） | PASS |
| 3 | 端点仍 59 | 五动词 `@*Mapping` 计数（方法级口径） | **59** | `CAT-02`（`CAT-03` 另锁 80 = 59+21 类级） | PASS |
| 4 | 三禁词命中 0 | 两把尺：数据面 + 代码位 | **0 / 0 / 0** | `CAT-08` | PASS |

**判据 1 的方法教训**：`ToolOutcome.java:11-17` 末位常量 `DISABLED` **不带尾逗号**，
用「逗号分隔」的文本正则取枚举会恒得 6 → 假失败。改反射后与 `CAT-09` 的 `Set` 全等断言一致。
同型坑：`Sort-Object Name -Descending` 选 jar、`static final int` 运行期反证，均属「尺子本身失效」而非系统缺陷。

**判据 2 的代码位**：`src\main\java\com\zl\d54\tool\draft\TicketDraftStatus.java`——
枚举体三常量后紧跟 `;`，其下是 `ttlSeconds <= 0L` / `createdAt == null` / `now == null` / `raw == null` 四个校验分支
与 `for (TicketDraftStatus s : values())` 的解析循环。**过期态是读时派生态，不入枚举**（`application.yml` L289 注释同口径），
故 3 值不因「过期」语义而扩为 4 值——扩值属 L1 熔断（封闭枚举）。

## 2. 三禁词的两把尺（CAT-08 口径，`D54CatalogGuardTest.java:191-234`）

| 禁词 | 真危害 | 数据面命中 | 代码位命中 |
|---|---|---|---|
| `two_ticket_draft` | 把证据/数据面投向跨线表 | **0** | **0** |
| `order_info` | 同上 | **0** | **0** |
| `maintenance_ticket` | 该表在真库**不存在**（42S02），引用即证据失真 | **0** | **0** |

- 数据面作用域：`src\main\resources\db\*.sql` + `src\test\resources\d54-table-fixtures\**`，实测件数 **≥ 11**
  （断言 `dataFace.size() >= 11` 防「作用域定位失败导致空洞假 0」）。
- 代码位作用域：`src\main\java` + `src\test\java` 全量 java，逐行判定并**排除注释位**（`*` / `//` / `/*` 起始行）。
- 两处豁免（均为必要豁免，非放水）：
  1. 注释位写「禁 `order_info` 冒充」属合规声明；
  2. 工具名 `query_maintenance_ticket` 是注册面事实，判定时先剥离该字面量，
     再用**词界尺** `(?<![A-Za-z0-9_])maintenance_ticket` 判裸表名。
- 首轮自纠：我曾把 `@DisplayName` 文案本身算作命中，判出假违例 → 现以字符串拼接构造 token（源码 L196 `"two_" + "ticket_draft"`），扫描器自身不含完整字面量。

## 3. 真库侧的存在性对照（禁词的所以为禁）

| 表 | 真库状态 | 本代处置 |
|---|---|---|
| `maintenance_ticket` | **不存在**（`SHOW TABLES LIKE '%maintenance_ticket%'` → 0 张；实调报 42S02） | 工具 `query_maintenance_ticket` 的数据源只能是夹具/corpus，文档已按此口径写，不冒充真表 |
| `two_ticket_draft` | 存在，**0 行** | 跨线禁引用；本轮未读写 |
| `two_ticket_approval` | 存在 | 同上（见 `d43-audit-growth.md` §5） |
| `order_info` | 存在，**4 行**（他线业务数据） | 跨线禁引用；本轮未读写 |
| `one_ticket_draft` / `one_ticket_approval_audit` / `one_auth_principal` | 存在，3 / 15 / 4 行 | 本线真实数据面（本代夹具与留痕） |

## 4. 封闭面复扫（与 `verify/closure-scan.md` 互为独立两次扫描）

| 项 | 值 | 口径 |
|---|---|---|
| 方法级端点 | **59** | 五动词计数，`CAT-02` |
| 含类级注解总数 | **80** | 59 + 21 类级前缀，`CAT-03` |
| 控制器文件 | **21**（窄）/ **22**（宽，差集唯一 = `ControllerAccessLogAspect.java`） | `CAT-01 / CAT-04` |
| 类级前缀去重 | **17** | `CAT-07`（另锁零裸 `/api/`） |
| `import` 跨线 | **0**（main 与 test 皆 0） | `com\.zl\.d\d+\.` 且 NN≠54，行首为 `import` |
| 全文跨线引用 | **2**（`ChatSessionPO.java:15` Javadoc `{@link com.zl.d17…}`；`TraceIdFilter.java:34` request-attribute 键 `com.zl.d01.springai.logging.REQUEST_ID`） | 非依赖，不入封闭性反例 |
| 本代净新增能力开关面 | 见 `demo-matrix.md` | 反射/配置绑定双证 |

## 5. 零命中与「不可达」的区分（取证纪律）

| 扫描项 | 结果 | 定性 |
|---|---|---|
| 工具直调 HTTP 入口 `Mapping("...tool|invoke|execute...")` | 0 | **机制性不可达**（非缺陷）：E1 末环、E4 工具注入、E5 的 `idempotentHit` 字段位在 HTTP 面无法形成 → 报告记 `NOT RUN` |
| 故障注入键 `fault.inject` / `injectFault` / `FAULT_INJECT` | 0 | 同上，E4 端到端无法注入 |
| `MockAiChatService#chatWithTools` 是否选工具 | L191-198 显式不选 | 代码位证据，支撑上一条 |
| yml 内 `24780` 字节锚 / `Files.size(*yml)` | 0（A-34 改动前复扫） | 故改 4 行注释不触发任何字节锚断言 |

「命中 0」与「命令报错」在本代分开记录：例如 Q17 首轮因参数模式拼接截断报 `SQLSyntaxErrorException`，
按 §9.3 纪律换独立写法（先赋值再传参）复算，得 `min_len=35 / max_len=35 / kinds=1`——
**报错不得写成零命中**。

## 6. 判定

| 判据 | 判定 |
|---|---|
| KP67 四项（7 / 3 / 59 / 禁词 0） | **PASS** |
| 附带的机制性不可达三项 | **NOT RUN**（非 FAIL，根因已定位到代码位） |

---
产物：`D54-s18` / `D54-s26` / `D54-s28` / `D54-s29` / `D54-s30` / `D54-s32` 与 `D54-s31`（真库只读）现算汇总；LF、无 BOM。
