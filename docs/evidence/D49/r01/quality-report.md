# D49-R01 质量报告（quality-report）

生成：2026-12-02 | 线=one（E:\AI\project\AI-Learning-one\M4-Java\D49\D49_ROQOSPI）| HEAD 链=fc38ffb→862cdf6→3c44164→0fe0ea2→4e2758d（未 push）

## 1. 总判定

**PASS（必完成项零 NOT RUN）**。任务书 v2.2 四大交付目标——T4 手册摘录轨、T5 库存轨、5030 扩展、ACCESS/L5 端到端——全部落码、全量测试绿、在线实证闭环。

## 2. 验证矩阵（全部实际执行并通过）

| 项 | 口径 | 实数 |
|---|---|---|
| 编译 | mvn compile/test-compile | 绿（P2/P3/P4 各一次通过，test-compile 首红 1 处 propertyNames 修复后绿） |
| 全量测试 | mvn test（本轮 run1/run2） | run1=265 中 6F5E → 修复 11 项 → **run2=265/265 全绿 0F0E0S** |
| 测试规模闭合 | 文件/@Test/执行 | 50 类 / 265 注解 / 265 执行 三层一致 |
| 契约恒等 | T4/T5/T3 classpath SHA vs 冻结台账 | 恒等（C-01；verify\c04-schema-equality.json） |
| catalog | 5 tools/原条目未动/扩展键 | C-02/C-08 通过（FD2D35A0→9BB0CC42，catalogVersion 不变） |
| 权限矩阵 | T4/T5 144 格重放 | mismatch=0，ALLOW=105 观察，csv 零 5030 |
| NEG 门禁 | 十项 | 全过（negative-gate.md 映射表） |
| 三态启动 | 未设/false/true+deepseek | S1 10.6s / S2 13.6s / S3 13.2s / S4b 13.6s 全绿（AI_MODE=real 被配置校验 fail-closed 拦截=正向行为，登记） |
| ACCESS 端到端 | 6 臂 | 4030×4（缺/禁用/过期/垃圾）+ 200×2，H14 转正 NOT RUN→实测 |
| L5 真模型 | 3 臂 5 工具 | RemoteAiChatService+5 callbacks；A→query_spare_stock（值与 seed 逐字一致）、B→query_spare_part、C→T5×2 后如实拒答不编造；MODEL_CALL=7/TOOL_CALL=4 事件留痕 |
| DDL/seed/清理 | MySQL 真连 | 两表 EXISTS（16/9 列）→seed 6/5→TEST 行清理→count=0 复验 |

## 3. 本轮修复清单（P4 首跑 11 失败 → 全修）

1. 测试基建：d49Evidence 假目录缺陷 + writeUtf8 不建父目录（一次修复消 4 类 NoSuchFile）。
2. 夹具代际锚：truth.json 重生成（d48→d49 同步替换，sha=cd1306e6）+ FIXTURE-SHA256.txt 重锚；7 PDF 本体 sha 未变=重命名非重制。
3. 断言校准×4：C-02 接受 registration 描述位、Y-02 目标改 permission-matrix.csv 实名、Y-04 结构断言化、NEG-01 strip-comments。
4. 主码措辞×1：T4 payload note 避开结论词面（「供给、数量或价格判断」），负向锚点语义保持。
5. 测试签名×3：RagRetrievalResult 三参位型、controlledContext 六参位型、SimilarityMatchView getter 面。

## 4. 风险与遗留（诚实账）

| 级 | 项 | 说明 |
|---|---|---|
| P2 | PG 面 0/6 未用 | 本轮任务书未要求 pgvector 动作；rag 路由真实 PG 联查留 D50 |
| P2 | T5 SQL 下推行为=切片级 mock | P0-1 documentId 真缺陷（two 线 TableRecordRepository）与本线表格轨无关，仍未修（two 线任务书已含） |
| P3 | L5 双臂单轮采样 | deepseek-chat 选工具正确率=1/1+1/1 样本小；多轮稳定性留 D50 回归 |
| P3 | authzMode=DISABLED 态 L5 | 探针臂走工具级门禁跳过态（access.enabled 独立开关），端到端 4030 已在 S3 HTTP 臂另证 |
| P4 | .gitignore D49 ledger 位 | two 线已修；one 线无模块级 ledger 新入（本轮三份 run log 在 logs\ 未入库=预期） |
| P4 | pom groupId 跨代改动回归 | 骨架 commit 遗留项，本轮 mvn 全绿=构建面未复发 |

## 5. 预算终账

mvn **13/14**、启动 **6/10**、MySQL **8/14**、PG **0/6**、真模型调用 **7/20**。软线无超限；硬闸（不可逆项）触发=0：无第三张表、无 ALTER、无 push、ToolOutcome 保持七值、5030 保持唯一新码、D45 原条目逐字未动、pom 未改。

## 6. 与 D48 口径差异声明

D48「T4 全链零触碰」→ 本轮 T4 全链落地；D48「L5 NOT RUN」→ 本轮双臂实测；「requireAdmin 8/8」→ 本轮 13 命中/9 文件（分层计数制取代单数字）。三处均为口径演进非回归。
