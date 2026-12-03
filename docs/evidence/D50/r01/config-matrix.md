# 配置矩阵（D50 R01，键名逐字取 `application.yml` 实测原文）

作用域：`app.tool.**`，实测位于 `D50/D50_TSAID/src/main/resources/application.yml` **L257–276**。

| 键 | 行号 | 占位表达式（原文） | 缺省 | 代码真值源 |
|---|---|---|---|---|
| `app.tool.t3.enabled` | L259 | `${D50_TOOL_T3_ENABLED:false}` | false | `ToolDescriptor.T3_ENABLED_KEY` |
| `app.tool.t4.enabled` | L261 | `${TOOL_T4_ENABLED:false}` | false | `ToolDescriptor.T4_ENABLED_KEY` |
| `app.tool.t5.enabled` | L263 | `${TOOL_T5_ENABLED:false}` | false | `ToolDescriptor.T5_ENABLED_KEY` |
| `app.tool.concurrency.max-inflight` | L274 | `${TOOL_CONCURRENCY_MAX_IN_FLIGHT:4}` | 4 | `ToolConcurrencyGate.DEFAULT_MAX_IN_FLIGHT`（引用 `MAX_TOOL_CALLS_PER_TURN`） |
| `app.tool.chain.max-wall-ms` | L276 | `${TOOL_CHAIN_MAX_WALL_MS:29000}` | 29000 | `ToolExecutionService.DEFAULT_CHAIN_MAX_WALL_MS` |

## 已声明的不变量（yml L264–272 注释原文要点）

1. 键名按 H12 命名令**不带代际号**；
2. 缺省值唯一真值源在代码常量，yml 只做注入与覆盖（H16，禁另立第二个数字）；
3. `max-inflight` 缺省 4 与 `maxToolCallsPerTurn` 同源；
4. `max-wall-ms=0` 语义为「不启用」而非「全拒」。

## 与本矩阵冲突的实测发现（DEF-H，登记未改）

T3 的环境变量名 `D50_TOOL_T3_ENABLED` **带代际号 `D50_`**，与同文件 L266 的自述规则（第 1 条）
以及 T4/T5 的 `TOOL_T4_ENABLED`/`TOOL_T5_ENABLED` 形态不一致。运维后果：按
`TOOL_T3_ENABLED=true` 注入将静默无效（占位符名不匹配，回落 `:false`）。

未在本代修正的原因：环境变量名属**外部注入接口**，改动会使既有部署脚本失效，且涉及
`D49` 期落地的键（跨代资产，L1 须显式授权）。列为待用户拍板项。

## 未配置化清单（现状如实登记）

- `MAX_TOOL_CALLS_PER_TURN`（上限一）——无键、无环境变量；
- 五工具 `deadlineMs`——D45 冻结值，写在 `ToolRiskMetadata` 常量；
- `ToolGuardConfigurer` 的 `max-inflight` 绑定带内联缺省（L35 `@Value("${app.tool.concurrency.max-inflight:" + ...`）
  而 `max-wall-ms` 无缺省（L38），两者容错姿态不同，属刻意差异还是遗留不一致，已在
  D50-01 §6 作为待确认项列出。

## 数据源侧相关键（对照，非本闸范围）

`app.pgvector.*`：`enabled=${PGVECTOR_ENABLED:true}`、`host=${PGVECTOR_HOST:192.168.200.153}`、
`port=${PGVECTOR_PORT:5432}`；MySQL 主源 `url=${MYSQL_URL:jdbc:mysql://127.0.0.1:3306/ai_db?...}`。
密码一律环境变量注入，本代证据件未记录任何明文凭证。
