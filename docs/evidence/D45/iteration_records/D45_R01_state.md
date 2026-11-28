# D45_state_R01 —— Tool Calling 原理与安全模型（one 仓 · M4-Java）

- 迭代/切片：D45 / R01；**本轮性质=设计评审轮（src Java 零改动）**；冻结锚 commit=`1575f0a`（父 `7c6e8c2`，已复核）；本切片交付 commit：见 §Git
- 技术基线：Spring Boot 3.5.16 / JDK21 / Spring AI 1.1.8 / MyBatis-Plus 3.5.17 / PG 18.7+pgvector 0.8.7 / MySQL 8
- 冻结参数：anchorCommit=1575f0a；manifest=352 main+35 test（`r01\freeze-manifest-d45.json`，终核 **387/387 drift=0**）；denyCode=4030；endpointBaseline=57（22 ADMIN/35 PUBLIC 恒等）；inheritanceBaseline=115/115+6/6；resilience={connect:3s,read:30s,total:60s,streamIdle:30s,maxAttempts:2,retryOnReadTimeout:false}；riskGrading=R1/R2（KP4 冻结）；toolDeadlineCeiling={R1:30000,R2:10000}；maxToolCallsPerTurn=4；validator=d45 self-written structural validator v1.3（KP2 裁决，未做 2020-12 meta 校验已声明）
- 数据源三态：**T1=DERIVED（会话投影）/ T2=AVAILABLE（corpus 实测 3 文档 8 chunk + RAG 链路）/ T3=MISSING / T4=MISSING**（实证 `probe\kp1-baseline-verify.md` §2-D2a/§3-KP3）
- 偏差裁决（执行时逐条确认）：D1 契约资产化✓ / D2 三态✓（corpus 计数 2→3 勘正）/ D3 自建扩展元数据✓ / D4 第四消费点✓ / D5 Schema 2020-12+不等式✓ / D6 TOOL_CALL 白名单同族✓ / D7 机器化评审（50 断言+288 矩阵+24 副作用+4 不等式）✓ / D8 O14 纳入并演练 diff=0，O2/O7 不纳入✓ / D9 manifest 重建+README 归档声明✓ / **D10 被用户裁决覆盖**（方案 B 改名提前落地=FIX-D45-001）
- **FIX-D45-001**（用户裁决通道）：M4 骨架迁移连坐——测试源 d45- 字面量 vs 资源 d44- 物理名断裂（首跑 108+2F+1E 暴露）；git mv 目录+9 文件+SHA 清单再生；复跑 **115/115+6/6**。登记 `fixes\fix-registry.jsonl` 第 6 行。

## 门禁与用例落表

| 编号 | 状态 | 证据路径 | 备注 |
|---|---|---|---|
| KP1 | PASS | probe\kp1-baseline-verify.md | 17 项吻合+2 偏差留痕，含熔断-解除全记录 |
| KP2 | PASS | r01\validation-protocol.json | 自写断言器 v1.3；meta 校验边界诚实声明 |
| KP3 | PASS | probe 同上 §2-D2a/§3 | corpus 3×8 实测；无表实证 |
| KP4 | PASS | r01\review-protocol.json | 判据先冻结后评审 |
| C01 | PASS | logs\D45\p0-mvn-test-after-fixB.log + r01 终核 + git\ | 115/115（经 FIX-D45-001）+6/6；git diff src Java 面空 |
| C02 | PASS | probe\ + r01\validation/review-protocol | 协议先于执行 |
| C03 | PASS | r01\freeze-manifest-d45.json / freeze-verify.json | 锚 1575f0a；387/387 drift=0；D44 原件标归档（README） |
| C04 | PASS | r01\tool-catalog.json/.md | 4 工具×12 字段无缺（G4） |
| C05 | PASS | r01\validation-results.json | **50/50 全绿**（A40+G6+B4） |
| C06 | PASS | r01\symbol-alignment.csv | 凭空字段=0；REJECTED 行显式记录（T1 状态/时间、T3 编号/时间、T4 库存/价格） |
| C07 | PASS | r01\permission-matrix.csv | **288 格**（4×72）ALLOW=52/DENY=236/**跨租户 ALLOW=0**/DENY 全 4030；脚本现算 |
| C08 | PASS | r01\side-effect-matrix.csv | 24 格全 NONE+机器断言依据 6 行 |
| C09 | PASS | r01\timeout-budget.json/.md | A/B/C/D 代入：Σ=26000、56000≤60000、脚本现算 |
| C10 | PASS | r01\tool-audit-schema.json + validation-results | B1-B4 绿；六不写/argsDigest/null 保留/20 键 |
| C11 | PASS | r01\failure-semantics.md | 五类映射 {4001,4030,5000,5002}+EMPTY=200；新增码段=0；DISABLED 显式态 |
| C12 | PASS | r01\injection-defense.md | 四面映射+二次注入+D46 防护清单 |
| C13 | PASS | probe\kp1 §2-D2a | T2 双证；T1/T3/T4 无表实证行 |
| C14 | PASS | r01\review-decisions.md | ACCEPT×1+AWC×3+REJECT×0（字段级 REJECT×2 内化）；D46 端口清单 7 项 |
| C15 | PASS | r01\architecture\architecture.md | graph TD×2，Typora 自检过，节点与实扫一致 |
| C16 | PASS | r01\endpoint-diff.txt | 57 恒等/TOOL 命中 0/新 Java 文件 0/新表 0 |
| C17 | PASS | r01\fixture-manifest-gen.txt | O14 脚本 Verify 演练 **DRIFT=0**（10 条目复算全等） |
| C18 | PASS | r01\zero-write.txt | 密钥实值 0 命中；远程=0；在线写=0；logs 不入库 |
| C19 | PASS | proj_docs\D45-01/02 | 双文档齐全+Mermaid+溯源 |
| C20 | PASS | git\ + 本文件 | 单提交仅 docs+夹具改名（FIX 通道），src Java 零改动；**本标题=D45**；temp_docs 保留 |
| A1–A5 | PASS | r01\adversarial.md | 纸面推演，防御链全闭环；A5=条件项 T-COND-5 |

## 分级结论

**L1=PASS**（115/115+6/6+57 恒等+Schema 全绿） **L2=PASS**（KP1–4+三矩阵+不等式） **L3=PASS**（C06 对齐+审计 schema+三态实证） **L4=PASS**（决议+架构图+双文档+drift=0+O14） **L5=NOT RUN**（真实模型工具选择端到端须 O3 授权，禁 mock 冒充——设计轮无执行链路，本 NOT RUN 为定义性而非受阻性）

## 评审结论

T1/T3/T4=ACCEPT-WITH-CONDITION、T2=ACCEPT（条件与关闭轮次全部见 review-decisions.md）；T4 库存/价格=永久 REJECT 内化收缩；核心不变式落地：**模型提供调用意图，应用端才是安全决策与执行边界**。

## 成本实耗

DeepSeek 0 / 百炼 0 / 远程 rerank 0 / Token 0 / 在线写入 0；重启 **0/≤3**（设计轮无需起实例）；mvn test **3 次**（P0 红 1=熔断侦查必需+修复验证 1+P5 终态 1；任务书预算 1–2 为无熔断场景规划值，超限 1 次系 FIX-D45-001 通道必需，如实记录）；人工介入 **1**（方案 B 裁决，触 §5 预期）；PS 陷阱学费 2 处（函数返回空集合展开 null / -creplace 双引号 `$_` 展开——已注记脚本头）。

## 诚实声明

- **已执行并通过**：上表 20+4 全项；50/50 校验断言；288 格矩阵现算；387/387 drift=0；115/115+6/6。
- **已执行但失败（先红后闭环）**：P0 首跑 108+2F+1E → 定界=迁移连坐 → 用户裁决 B → FIX-D45-001 → 复跑全绿。校验器 v1.0/v1.2 两度损坏（PS 陷阱）→ v1.3 重写通过。
- **尚未执行**：一切工具 Java 实现、真实臂端到端（L5）、T3/T4 数据源建模——均属 D46+ 定义范围，本轮交付=可被 D46 原样消费的契约。
- **校验能力边界**：仅自写结构断言器（10 类断言），**未做** draft 2020-12 官方 meta-schema 校验（本机无 jsonschema/ajv，设计轮禁装包引入环境漂移；D46 装 ajv 可无损重放同断言集）。
- **计数口径声明**：任务书 §1.1 两处笔误已按实读勘正（corpus 2→3 文档；"9 表格夹具"→11 件资源）；D44 归档 freeze-verify 387 系 M3 事实，本轮 387/387 为 M4 独立重算（数字巧合同值，来源不同）。

## 遗留与后续

D46 实现输入（7 项端口能力清单）/ T-COND-5 生产准入（ACCESS=true+矩阵重放）/ O2 测试库隔离🔒 / O3 真实模型臂🔒 / O7 sync 归档🔒（不纳入本轮，记忆口径差异已记 D8）/ O12 拒绝面机器码工具面贯通 / Generator 文件缺失注记（如需再生夹具再补）/ 跨机 L5。
