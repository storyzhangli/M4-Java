# KP1 基线复核记录（D45 R01 · M4-Java · 2026-11-28）

> 结论：**§1.1 静态事实全部吻合；动态基线 115/115 不成立（实测 108 + 2F + 1E）——根因=骨架迁移体缺陷，触发熔断条件 6，已停止并请示（H1 禁设计轮自修）。**

## 1. 吻合项（全 PASS）

| 项 | 任务书声称 | 实测 | 判定 |
|---|---|---|---|
| 锚 | 1575f0a（父 7c6e8c2），干净 | 1575f0a9760e…，porcelain=0 | ✓ |
| main | 352 | 352 | ✓ |
| src/test 件面 | 35（22 java+1 js+1 yml+9 夹具*） | 22+1+1+**11 夹具**=35（*任务书"9 件"系笔误，11 件为实） | ✓ 计数成立 |
| 端点 | 57 | 57 | ✓ |
| tool 命中 | 0 | 0（org.springframework.ai.tool / @Tool 皆 0） | ✓ |
| ChatModelPort | 2 方法（requestOptions/reasoningContent） | 一致 | ✓ |
| PermissionScope | record+of(ctx,sentinel)+matches+matchesDocument | 一致 | ✓ |
| AuthContext | record+REQUEST_ATTRIBUTE=com.zl.d45.access.AuthContext | 一致 | ✓ |
| Resilience 默认值 | connect 3s/read 30s/total 60s/idle 30s/attempts 2/retryOnReadTimeout false/backoff 200ms×2.0≤5s/j0.2 | 逐项一致 | ✓ |
| ModelCallRecord | 17 字段+EVENT_TYPE=MODEL_CALL | event+17 键白名单一致 | ✓ |
| DeviceChatService | 不注入 FormalTicketPort | 注入 6 依赖，无 Port（H3 结构级保证实证） | ✓ |
| DisabledFormalTicketPort | @ConditionalOnMissingBean+UOE | 一致 | ✓ |
| 枚举词汇 | CandidateStatus/TicketCategory/ConfidenceLevel/InformationSource | CANDIDATE,NEEDS_CLARIFICATION / ELECTRICAL,MECHANICAL,COOLING,CONTROL,SENSOR,SAFETY,UNKNOWN / HIGH,MEDIUM,LOW / USER_STATED,SESSION_INFERRED,MODEL_INFERRED | ✓ |
| DeviceInformation | deviceModel/deviceSerial/faultCode/occurrenceInfo/observedSymptoms | 一致（**实为 class+getter 非 record**，词汇表仍有效） | ✓ 勘误入档 |
| SQL schema | 7 件 | 7 件一致 | ✓ |
| javap（JDK21 实跑） | ToolMetadata 仅 returnDirect；ToolCallingChatOptions 含 setToolContext/internalToolExecutionEnabled | 一致 | ✓ |
| JDK 路径 | D:\SoftwareInstall\JDK\JDK21 | **存在**（记忆路径 Java\JDK21 不存在，以任务书为准） | ✓ |

## 2. 偏差项

### D2a corpus 计数偏差（以实读为准）
任务书 §3.2 称"corpus 2 文档 6+ chunk"；实测 **3 文档 8 chunk**：
DOC-CNC-COOLING-001(3)/DOC-SERVO-TROUBLE-002(3)/**DOC-WORKORDER-SPEC-003(2)**。
第三件为工单规程文本（非工单实例数据）→ T3 三态维持 MISSING，注记语料含工单规程可作 D46+ 知识回落候选。T2=AVAILABLE 实证增强。

### D2b P0 测试红（熔断 6，BLOCKED，待裁决）
`mvn -B -o test`（模块目录，离线）：**Tests run 108, Failures 2, Errors 1**（基线应 115/115/0/0）。

**根因（三红+7 缺口同一原因）**：骨架提交 1575f0a 的 d44→d45 机械替换**触及测试源字面量但未同步资源文件名**——
- `TextTableExtractorTest`：`"/d45-table-fixtures/"` + `d45-pipe-table.md`/`d45-pipe-continuation.md`（物理名仍 d44-）→ 2 FAIL；
- `PdfTableFixtureTruthTest`：`DIR="/d45-table-fixtures/"` + truth 装载失败（@BeforeAll E）→ 连带 6 用例未执行（1 计 7 缺）；
- M3 原仓对照：同两类引用 `d44-table-fixtures`（当时 115 全绿），证明为**迁移连坐而非测试本坏**；
- 其余测试源 d45-doc-a/d45-guard-* 等 89 命中为测试桩命名，不依赖物理资源，**良性**。
- 逐类计数核对：22 类全执行，SUM=108=115−7（缺口全在 PdfTableFixtureTruthTest），账目闭合。

**修复通道（须用户裁决，H1 禁自修）**：
- **方案 A（推荐，最小）**：2 个测试源文件内 19 处路径/文件名 d45- 字面量回改 d44-（目录 2+文件名 17+注释 1），资源面零触碰，D44 证据链不伤，复跑 115/115；登记 FIX-D45-001（迁移缺陷修复通道，类 FIX-D44-001 先例）。
- 方案 B：资源目录+11 文件+fixture-truth 内部名全改 d45- ——实为 D46 改名窗口（任务书 D10 明言本轮不改名）提前，触 FIXTURE-SHA256 重算与归档路径面，改动半径大。

## 3. KP2–KP4 裁决（不受熔断影响项先行冻结）

- KP2 校验能力：python jsonschema **不可用**（import 失败）、node v22.23.2 有但 **ajv 未安装** → 裁决=**自写 PowerShell 结构断言器**（C05 八项断言+审计 schema 断言），交付中声明**未做 draft 2020-12 meta 校验**（诚实降级，H9）。
- KP3：见 D2a + 无表实证（7 schema 文件枚举无设备/工单/备件表；15 Mapper 无承载读语义者；device_status 0 命中）。
- KP4：R1/R2 判据、矩阵维度、断言清单、不等式参数、重启预算 ≤3 按任务书原样冻结（§3.4 值域）。

## 4. 状态

**本轮已停**（熔断 6）。设计资产 P1–P4 内容不受测试红影响，待 FIX-D45-001 通道裁决后可继续。C01/L1=BLOCKED。

## 5. 熔断解除记录（2026-11-28，用户裁决后）
- 用户裁决=**方案 B**（覆盖任务书 D10 本轮不改名 → 改名窗口提前）：git mv 目录+9 文件 d44→d45，FIXTURE-SHA256.txt 物理再生（9 件 sha-invariant / fixture-truth.json 因迁移内容已变如实重记）。
- 复跑：`mvn -B -o test` **115/115 BUILD SUCCESS**（logs\D45\p0-mvn-test-after-fixB.log）+ node 前端 **6/6**（tests 6 pass 6 fail 0）。
- FIX-D45-001 已登记 fixes\fix-registry.jsonl（第 6 行，VERIFIED）。
- 附加发现：M4 缺 D44TableFixtureGenerator.java（非执行类不影响计数，d45 manifest 35 件构成注记）；归一化哈希证明 352/352 语义等价（r01\normalized-hash-proof.txt）。
- KP1 最终判定：**PASS（含 FIX-D45-001 修复通道）**；KP2/KP3/KP4 裁决见上。
