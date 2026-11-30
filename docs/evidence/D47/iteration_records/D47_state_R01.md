# D47_state_R01 —— 只读故障知识检索工具 search_fault_manual（one 仓 · M4-Java）

- 轮次：R01（功能轮）｜日期：2026-11-30｜基线锚：`32add4a`（D47 骨架，本轮全改动未提交前恒为该锚）
- 任务书：`docs\temp_docs\D47\D47-项目迭代任务书Prompt-只读故障知识检索工具.md`（341 行全读）
- 协议：`docs\evidence\D47\r01\d47-protocol.json`（frozenAt 后仅追加 finalResults 节，冻结值零回改）

## 1. 交付结论

**T2 `search_fault_manual` 全链路交付：契约逐字节消费 D45 冻结 Schema（SHA16=fd51cb5a84afce85）、复用既有检索服务（零第二套 RAG）、六字段白名单出参、权限证据分层、空/越权/不可达三态分证。全量回归 169/169 F0E0S0（148 迁移基线 + 21 新用例），mvn test 预算 3/5。**

R01 期间自扫并修复缺陷 3 项：

| ID | 级别 | 缺陷 | 根因 | 修复 | 锁 |
|---|---|---|---|---|---|
| FIX-D47-001 | 重大（evidence-chain，迁移即爆） | d47 夹具 `fixture-truth.json` manifest 行仍记 D46 时代哈希（40a021d0… vs 实际 2c138b6a…） | 骨架改名未回刷 manifest；迁移后 `fixtureManifestIntegrity` 必红 | 程序化重算该行（非手编、非弱化断言）；`.gitattributes` 补 D47 夹具 -text 行（KP1 授权项） | 迁移基线实跑 148/148 复验 hashMismatch=0 |
| D-47-001 | 重大（审计忠实性） | `audit` SUCCESS→`resultCount=1` 硬编码系 T1 时代语义，T2 多命中场景失真（3 条命中记 1 条=计数谎报） | D46 唯一工具为单设备投影；H7 改造时该分支未随 T2 泛化 | 信封取数 `successResultCount(payloadJson)`：T2 读 resultCount 真值；T1 payload 无该键回落 1（既有样例零漂移） | Z4 断言审计计数=回注载荷 resultCount 同源 |
| CC-1 | 契约升级（非缺陷，协议预登记） | R03 锁 L84 期望 unknown 工具 `riskLevel="R1"`，与 H7 meta 查表分派冲突（全量必红） | D46 时代「名字忠实但元数据借 T1 面」是过渡语义 | 升级为 UNKNOWN 三键断言（riskLevel/dataOrigin/dataSource），toolName 忠实断言保留——**更强非弱化** | Z2.unknownToolMetadataNotT1 + R03 原用例改写 |

测试自身缺陷（非主码，如实记录）：Z3 Y3-1 首版用「冰箱制冰机滤芯更换」作无匹配词，被 corpus bigram 词面命中判 SUCCESS——换全零重叠词「企鹅滑雪板」（语料 grep 五词计数全 0 验证）后绿。教训入协议 lessonsCarried。

## 2. KP 门禁终局

| 门 | 结论 |
|---|---|
| KP1 夹具完整性 | PASS（FIX-D47-001 修复后 10 条目 hashMismatch=0） |
| KP2 corpus 真实性 | PASS（chunks=8；三组真实故障词各 hits=3，字段全真） |
| KP3 Schema meta 合法 | PASS（networknt 2.0.0 对照 2020-12 meta 零错，零新增依赖） |
| KP4 H7 分派 | PASS（T2 UNKNOWN 面 + AVAILABLE/corpus 实际路；T1 串值防回退锁在位） |
| KP5 PG 向量库 | PASS-限定：`d47_vector_store` exists=true 但 **rows=0**（JDBC 实测，只读 2 连接）→ 向量路端到端 EMPTY 属数据面事实 |
| KP6 装配路径复裁 | **归因修正**：`javac [debug parameters release 21]` 实测 + javap MethodParameters=8 → D46「-parameters 缺失」前提不成立；但 MTB 三变体 NULL_ARGS 行为仍复现=**行为性缺陷**（与编译标志无关）。唯一可靠路径=FunctionToolCallback.inputSchema(String)。D46 交付不回改 |

## 3. 主码改动（10 文件，全部工作区，未提交）

新增：`resources/d47/tools/search_fault_manual.schema.json`（D45 原文逐字节副本）、`tool/FaultManualSearchTool.java`（执行体，SearchOutcome 7 组件含 dataSource）、测试 4 类 21 用例。
修改：`KnowledgeProperties`（+toolDataSource）、`ToolDefinitionFactory`（T2 三件+readRaw）、`ToolNames`（注释）、`ToolRiskMetadata`（T2 元数据+UNKNOWN 面+of() 查表）、`ToolInputValidator`（validateFaultManualInput+t2Schema 懒加载）、`ToolExecutionService`（H7 分派/T2 支路/audit dataSourceOverride/runWithDeadline 泛型/5 参构造/D-47-001 修复）、`ToolRegistry`（T2 Bean）、`application.yml`（+`app.ai.knowledge.tool-data-source: ${D47_TOOL_KB_SOURCE:corpus}`）。
**pom 零改动**（H9，`git diff --stat -- "**/pom.xml"` 空=权威证明）。

## 4. 测试与证据

- 全量：`logs\D47\r01-full-1.log` —— 169/169 F0E0S0，BUILD SUCCESS（2026-11-30 10:38）。
- 新用例映射：Z1=C03/C12｜Z2=C04/C05/C06/C07(Y1)/C11/A1/A3/CC-1｜Z3=C08(Y2)/C09(Y3)/A5/A6/C15(O-D46-5 双键)/D6 前提锁｜Z4=C18 链（`r01\chain\chain-events.jsonl`：MODEL_CALL→TOOL_CALL(SUCCESS/corpus/真命中)→MODEL_CALL，同 traceId，MODEL_CALL 显式标 mode=MOCK_PORT——stub 编排非模型行为证据，真实选择已由 D46 R02 OB-2 闭环）。
- verify：`verify\reuse-structure.json`、`verify\authz-predicate.json`、`verify\budget-inequality.json`。
- 只读恒等复验：HEAD=32add4a／端点=57（method 级 mapping 现数）／tool 包 DDL·jdbc=0／功能性 d46 残留=0（3 处为溯源注释）／测试外 d47- 残留文件=0。

## 5. 预算终账

mvn test **3/5**（基线 1／Z 组定向 1／全量 1）｜应用重启 **0/4**（链记录走测试态探针）｜远程模型调用 **0**｜PG 只读连接 **2**（探测）｜在线写 **0**。

## 6. 诚实声明

「已执行并通过」：主码 10 件、21 新用例、全量 169、恒等复验、链文件落盘。「已执行但首跑失败（测试自身）」：Z3 选词 1 例、Z4 `getType→getMessageType` 编译错 1 处（均修后绿）。「未执行（NOT RUN）」：跨租户**端到端** DENIED（向量表 0 行，数据面缺行；已交付谓词结构证明替代，见 authz-predicate.json）；L5 真实模型选 T2 探针（本轮零在线需求，禁未授权调用）；向量路端到端 SUCCESS 臂（需 seeding，转 D48）。「遗留」：O-D46-7（d46/d47 凭据表）、T3/T4 工具、端点接线、Y2 端到端补强。

## 7. 提交链

单提交「D47 项目迭代R01 只读故障知识检索工具」，不 push（用户纪律）。temp_docs 探针/脚本不入库（gitignore；如需归档另行 `git add -f` 授权）。
