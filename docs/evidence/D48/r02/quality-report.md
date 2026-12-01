# D48-R02 质量报告（缺陷扫描 → 修复 → 回归验证）

- 轮次：D48-R02（整改轮），基线锚 = R01 链头 `c692aab`
- 日期：2026-12-01
- 范围：R01 交付的 T3 工单候选投影全链（TicketCandidateStore / MaintenanceTicketTool / ToolExecutionService 注册表 / DeviceChatService 接线 / 三态开关 / 证据件 / 文档件）
- 终态：**232/232 全绿（0F/0E/0S）+ 启动冒烟 PASS + 缺陷 8/8 修复闭环**

## 1. 结论摘要

R02 对 R01 交付面做系统性缺陷扫描，定案 **8 项缺陷（P1×3 / P2×4 / P3×1）**，全部修复并以
新增回归用例锁定（+6 用例）。无 P0；最重缺陷为 **F-01（T3 数据源唯一生产接线零测试覆盖）**——
与 D47 R02「生产类零覆盖」同型，属第三代复发的编制惯性风险，已补 5 用例接线锁。
自产证据件发现 **F-04 数字失准**（requireAdmin 触点算术错误），性质为「报告自身取证错误」，
教训已沉淀（§6）。

## 2. 扫描覆盖面

| 扫描面 | 对象 | 方式 | 结果 |
|---|---|---|---|
| 主码精读 | MaintenanceTicketTool(386→392 行) / TicketCandidateStore(69 行) / ToolExecutionService 构造与 execute 入口 / ToolInputValidator(151 行) / DeviceChatService 接线段 / RemoteAiChatService perToolCalls | 全文逐段 | F-02/03/06/08 命中；Validator volatile 懒载、注册表分派、总闸、perToolCalls 局部 Map **合规** |
| 线程安全 | Store synchronized+LRU、ToolOutcome 不可变、quote 转义 | 全文 | 合规（无注入面、无共享可变逃逸） |
| 基线卫生 | HEAD/porcelain/.gitignore(`/logs/*`)/ledger 入库面/pom | 实测 | 合规（one 线无模块级 ledger 误入库） |
| 测试覆盖 | 全 test 目录 45 类对生产类引用矩阵 | grep 交叉 | **F-01 命中**：DeviceChatService 0 引用 |
| 证据件一致性 | endpoint-inventory / protocol D8 / whitelist-audit / state §4 | 与代码实测比对 | F-04/05/07 命中 |
| 配置面 | application.yml t3 节（L250-256）/ schema SHA256 冻结值 | 实扫+重放 | 合规（T3 Schema SHA=`82EAC28F…9E8FF` 恒等） |

## 3. 缺陷清单与修复对照

| 编号 | 级别 | 缺陷 | 根因 | 修复 | 回归锚 |
|---|---|---|---|---|---|
| F-01 | **P1** | `DeviceChatService.handle` L108 `candidateStore.record` 接线=投影唯一生产者，全测试目录 0 引用 | R01 测试矩阵按工具面设计，生产接线面漏列 | 新增 `DeviceChatCandidateWiringTest`（真 store+mock 六依赖，W1~W5 五用例：字段一致性/null 置信度端到端 D5 缺省臂/非候选轮不落/异常轮零残留 failTurn 闭环/多轮时序） | W1~W5 |
| F-02 | **P1** | D10 注释推导式「4000×3=12000≤60000」与实际裁决（T3 deadline=8000、子上限证明式 30000+3×8000+5000=59000）矛盾 | 注释残留早期草案数字 | 注释改为「30000+3×8000+1×5000=59000≤60000（余量 1000）」 | 注释-行为一致性复核 |
| F-03 | P2 | Store javadoc 写「H3 禁写库红线」，H3 实为冻结契约；禁写库=H1 | 契约编号誊写错 | H3→H1 | 全文复读 |
| F-04 | **P1**（证据件） | endpoint-inventory/protocol D8 称「直接调用点 9 处（7 文件）+1=10」；实测=**8 处/8 文件**（1 处位于 PgVector 私有包装 L44），ADMIN 门端点=7 直接+3 间接=10 | 汇总行誊写时口径混叠（8 调用点误拆 9+1） | 两文件按实测口径改写并标注「R02 勘误」 | grep `policy\.requireAdmin\(`=8 命中复核 |
| F-05 | P2 | state §4 A 组行「PASS ×4」与表内 5 行矛盾（A-05 受控臂实为 PASS、生产真臂 NOT RUN 未区分） | 四态粒度压缩 | 改「PASS ×4（A-01~A-04）；A-05 受控臂 PASS/HTTP 真臂 NOT RUN」 | §1 纪律条文 |
| F-06 | P2（行为） | 详情视图分派大小写敏感：`cand-…` 前缀 + 大写 hex 后缀变体被**列表视图静默吞并**=误答（用户问单票得整表） | `startsWith`/`equals`/`[0-9a-f]` 三处均按字面大小写 | ①前缀 `regionMatches(true)` ②`REF_SUFFIX` 放宽 `[0-9a-fA-F]` ③命中比对 `equalsIgnoreCase` ④出参恒回显规范形（禁回显变体） | Y-11（变体①②+误吞反证） |
| F-07 | P2（文档） | whitelist-audit 并置结构位表漏列出参实际包含的 `formalTicket`/`truncated` 两键；存量行锚为 R01 旧行号（代码修改后漂移） | 表列不全+锚未随修 | 补 2 行、存量锚刷新为 R02 行号（L233/L243、L216/L231、L234/L244、L206/L217） | 与出参逐键比对 |
| F-08 | P3（注释） | Store Entry 注释「createdAt=timeFrom/timeTo 过滤依据」与候选态不谓词化（实际仅 faultCode 过滤）矛盾 | 措辞过度承诺 | 改「D45 过滤参数参考位——候选态不谓词化，见 listView note」 | 全文复读 |

## 4. 回归验证记录（区分四态）

| 项 | 命令/方式 | 结果 | 状态 |
|---|---|---|---|
| 全量测试 run1 | `mvn -B -o -pl D48_WOQADT test` | **编译失败**：`AiChatService.chat` 双重载歧义（新测试 any() 无类型） | 红灯→已修（`any(ChatInvocation.class)`） |
| 全量测试 run2 | 同上 | **232/232 全绿，0 Failures / 0 Errors / 0 Skipped**，46 测试类 | **PASS** |
| 增量恒等 | 226（R01 终账）+Y-11×1+Wiring×5=232 | 算术恒等 | **PASS** |
| F-06 零回归 | T3ExecutionTest 单类 | 16/16（Y-02 `CAND-000000000000`、Y-03 `CAND-zzzzzzzzzzzz` 均不受放宽影响：z 非 hex 仍 4001） | **PASS** |
| 启动冒烟（默认态） | spring-boot:run + `GET /api/v1/ai/health` | Started **5.739s**，health `code:200`，端口清理后 Listen=0 | **PASS** |
| 冒烟三态复跑 | enabled=true/false 双臂 | **未重跑**——本轮未触碰 @Component 构造器与配置装配面（H6 不强制），默认态单臂兜底已达成目的 | **NOT RUN（裁量豁免）** |
| protocol JSON | `ConvertFrom-Json` 回验 | PARSE-OK（顶层 13 键完整） | **PASS** |
| 证据件复跑漂移 | git diff 逐项 | `timeout-recheck.json` 仅 Jackson map 键序漂移（**7 键值全部恒等，含 assertB lhs=56000/rhs=60000**）；audit-samples index/empty.jsonl/chain-events 为时间戳+运行面更新（index 新增 keysPerSample=22/sixNoWriteScan=0 hits 为 R01 结论的回填非语义变化） | **PASS（判定为运行产物）** |

日志留痕：`logs\D48\r02-test-run1.log`（编译红灯，禁删留证纪律沿袭）、`r02-test-run2.log`（终账）、
`r02-smoke-default.log/.err.log`（冒烟）。

## 5. 修改文件清单

- 主码：`tool/MaintenanceTicketTool.java`（F-02 注释/F-06 分派四处）、`tool/TicketCandidateStore.java`（F-03/F-08 注释）
- 测试：`tool/T3ExecutionTest.java`（+Y-11）、`device/DeviceChatCandidateWiringTest.java`（**新增**，5 用例）
- 证据：`r01/endpoint-inventory.md`、`r01/d48-protocol.json`（D8 条）、`r01/whitelist-audit.md`、
  `iteration_records/D48_state_R01.md`（§4 A 行）、本件 `r02/quality-report.md`
- 运行产物随账：audit-samples 两件 / chain-events.jsonl / timeout-recheck.json / c04-schema-equality.json

## 6. 教训沉淀

1. **报告自身数字须复核**（F-04）：取证 grep 结果与汇总行是两个独立错误面——本轮首次出现
   「扫描对了、写报告时誊错」，规则固化：**证据件汇总数字必须从明细行现算，禁止手抄**。
2. **生产接线面是覆盖矩阵的固定列**（F-01，第三代复发）：D47 R02 Reader 零覆盖、D48 R01
   接线零覆盖同型——规则固化：每轮覆盖矩阵须显式列「数据源生产链」一栏，0 引用即红灯。
3. **注释即契约**（F-02/03/08）：数字、编号、承诺三类注释与裁决/行为不一致一律按缺陷计，
   不因「不影响运行」降级豁免（本轮 F-02 错误推导式若被后续引用将污染预算复算）。
4. **大小写鲁棒性属于静默误答面**（F-06）：模型侧自由文本进入程序分派判据时，字面大小写
   敏感=把格式变体吞进错误分支；修复采用「匹配放宽、出参回显规范形」双原则。

## 7. 遗留与后续（四态诚实）

- 沿袭 R01 遗留（本轮未扩面）：L5 真模型选工具=**0 次 NOT RUN**；`ACCESS_ENABLED=true` 端到端
  4030 真臂 **NOT RUN**；T4 全链零触碰；工单台账建表（§10-1）待用户授权；d45-d48 代际凭据表未建。
- 新增登记：无（本轮扫描面内缺陷已清零。schema `deviceSerial` pattern=`^[A-Za-z0-9._-]{4,64}$`
  本就大小写宽容——变体可真实到达执行体，故 F-06 为可达行为缺陷而非纯理论问题；修复全部落
  执行体层，**schema 冻结值 `82EAC28F…` 无需变更**（SHA 复验恒等），D45 契约资产零触碰）。
- 建议 D49 优先序：L5 真模型双臂 > ACCESS 端到端 > T4。
