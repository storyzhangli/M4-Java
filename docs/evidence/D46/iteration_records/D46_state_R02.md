# D46-R02 状态文件（在线取证追加轮）

- 轮次：R02（追加轮，O3 授权=用户指令「再启动，执行追加轮」，2026-11-29）
- 基线锚：R01 提交 `90d1ea0`（本状态文件产出即追加提交，不 push）
- 协议：`docs/evidence/D46/r01/d46-protocol.json#r02OnlineProtocol`（冻结先于花费，终账 actuals 已回写）

## 1. 结论

**L5 在线取证成立：真实模型（deepseek-chat）在真实应用链上正确选择 get_device_status、入参逐字正确、应用侧循环闭环；OB-1 PASS / OB-2 PASS。C15 在线态复算 PASS。T-COND-5 维持 NOT RUN。**

## 2. 预算终账

| 项 | 上限 | 实际 | 状态 |
|---|---|---|---|
| mvn test | 5（R01 已花 6/5 超支登记） | R02 追加 0 | 未起全量测试，全走探针 |
| JVM 重启 | 4 | 2 | 含 1 次偏差运行（见 §5-D1） |
| 真实模型调用 | 3 | 2 | 无重试（retries=0） |
| 在线写库 | 0 | 0 | chat_message/chat_session 全文本列 `LIKE '%r02-probe%'`=0 行（实测 SQL） |

## 3. 观测目标裁决

| ID | 裁决 | 关键证据 |
|---|---|---|
| OB-1 真实模型选对工具+入参逐字正确 | **PASS** | TOOL_CALL.toolName=get_device_status；argKeys=deviceSerial；argsDigest=`4f2c318e3432` 反算命中 SHA-256(`{"deviceSerial":"EQ-2026-0417"}`) 前 12，且与空格/大小写变体哈希可区分；首轮 completionTokens=51 与 tool_calls 语义一致 |
| OB-2 应用循环闭环（执行→回注→收敛） | **PASS** | 事件序 MODEL_CALL(1487ms)→TOOL_CALL(EMPTY,43ms,attempts=1)→MODEL_CALL(1640ms)；第2次 promptTokens 680>579 与 +137B 工具结果回注一致；终答 421 字符显式引用 matched:false/resultCount:0 |
| 链核对口径 | 已声明 | MODEL_CALL.traceId=null（探针直调无 HTTP 态，MDC 空，实证照此登记）；关联=同日志流行序+时间窗+TOOL_CALL.traceId=探针关联 ID `r02-probe-1795928359998`；不主张同 traceId 字段强等价（协议 correlationMethod 原文） |
| T-COND-5 ACCESS=true 重放 | NOT RUN | ai_db 无 d46 凭据表（information_schema 实测 0 行）；按纪律不建行不写库；本轮样例 authzMode=DISABLED 如实记录 |

## 4. C15 在线态复算（L186 不等式「含 mock 与在线两态」）

在线态实测：单轮 toolCalls=1 ≤ MAX_TOOL_CALLS_PER_TURN(4)；modelCalls=2 ≤ 1+4 守卫界；TOOL_CALL durationMs=43 ≤ deadlineMs=5000；attempts=1 ≤ MAX_ATTEMPTS(2)。R01 mock/JVM 态值不变。**C15 双态 PASS。**

## 5. 偏差与登记

- **D1（偏差）**：第 1 次探针运行误用 `SpringApplication.setDefaultProperties`——该属性源优先级低于 application.yml，`${AI_MODE:mock}` 胜出 → 装配出 MockAiChatService（`[BOOT]` 防呆断言捕获，真实调用 0 次、零副作用）。修复=改用 `run("--app.ai.mode=deepseek", ...)` CLI 属性源。教训：**覆盖 yml 占位符默认值必须用 CLI/env，不能用 defaultProperties。**
- **D2（取证通道变更）**：探针内存截获器（run 前挂 ListAppender）失效——Spring Boot 启动期重新初始化 logback 剥离既有 appender，探针侧计数=0。证据改由全量日志程序化提取（剥 ANSI 色码，JSON 行原文等值）；`logs\D46\r02-online-probe.log` 为完整母本。教训：**挂 appender 须在 `SpringApplication.run` 之后。**
- **D3（模型名事实）**：官方定价页脚注显示现行主模型名为 deepseek-flash（legacy 名仍受理）；本轮实调 `deepseek-chat` 两次均 SUCCESS，供应商未报模型名拒绝。yml 默认值 deepseek-flash 未动文件（H8），CLI 覆盖为 deepseek-chat 已在协议声明。

## 6. O 项增量

- **O-D46-1 关闭**（L5 在线模型侧；T-COND-5 权限开启态另立 O-D46-7=待有凭据表环境）。
- **O-D46-7（新增）**：ACCESS=true 在线重放未取证——阻塞点=ai_db 无 d46 凭据表；解禁条件=该表建立并 seed 后按协议追加一次重放（届时预算另议）。
- O-D46-2~6 状态不变（见 D46_state_R01.md；O-D46-6 autocrlf 漂移仍待授权）。

## 7. 证据索引

- `docs/evidence/D46/r02/chain-model-tool-events.jsonl` — 3 事件原文行（含 evidenceSeq）
- `docs/evidence/D46/r02/r02-summary.json` — 本轮裁决与 provenance
- `docs/evidence/D46/cost/r02-cost-ledger.jsonl` — 费用台账（1548 tokens；保守上界 ≤$0.000362 / ≤¥0.0026，官方定价页口径）
- `docs/evidence/D46/r01/d46-protocol.json` — r02OnlineProtocol 冻结+actuals 终账
- `logs/D46/r02-online-probe.log` — 全量日志母本（盘上，*.log 不入库，与 R01 口径一致）
- 探针源码 `docs/temp_docs/D46/probe-r02/D46R02Probe.java`（temp 区不入库，任务书禁删 temp_docs）

## 8. 诚实声明

「已执行并通过」：OB-1/OB-2 取证、写库=0 核验、argsDigest 反算、C15 在线态复算、费用台账登记。「未执行」：ACCESS=true 在线重放（T-COND-5，NOT RUN）、mvn test（预算耗尽，R02 全程未起）、「同 traceId 字段强等价」不成立（口径见 §3）。「待授权」：O-D46-6。密钥全程未打印/未落盘/未入库。
