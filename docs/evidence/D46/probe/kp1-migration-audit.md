# KP1 迁移连坐排查 — D46 R01（2026-11-29，P0）

## 1. 复核结果（§1.2 逐条，实测 vs 任务书）

| 项 | 任务书 §1.1 | 实测 | 判定 |
|---|---|---|---|
| HEAD | 33ab7dd | `33ab7dde5d6f…` | ✓ |
| 提交链 | 33ab7dd←b0ffe3a←b5e5711←922f542←a1a41a0←1575f0a←7c6e8c2 | 逐条吻合（7 条全中） | ✓ |
| 工作区 | 干净 | `status --porcelain` 0 行（复核时） | ✓ |
| main Java | 352 | 352 | ✓ |
| test Java | 2（两 guard） | 2：`PromptTemplateControllerGuardTest` + `OneVectorIndexControllerGuardTest` | ✓ |
| tool 包 | 0 文件 | 19 包中无 tool；`*Tool*.java` 全仓=0 | ✓ |
| 端点 | 57 | 57 | ✓ |
| 迁移前基线 | 10/10 | **Tests run: 10, F0 E0 S0, BUILD SUCCESS**（logs\D46\p0-baseline-10.log） | ✓ |
| 依赖混配 | 4.31.1 胜+三处 omitted+validator 2.0.0 在树 | dependency:tree 实跑逐行吻合（kp3-deptree-victools.txt） | ✓ |
| d45/D45 残留（main+resources） | 0 | 0 | ✓ |

## 2. 连坐发现（FIX-D46-001 候选，迁移窗口内闭环）

**F1 · FIXTURE-SHA256.txt 对 `fixture-truth.json` 记旧哈希**
- 物理：D46 `fixture-truth.json` 内容已 d46 化（d45 命中 0 / d46 命中 10），actual SHA=`40a021d0caeb8f66aaddf9720e80d497fb4588c3314d23f4e35eccfe5a07bd91`
- 清单：仍记 D45 代际值 `a5370ccf1dcb784c7eac85776a39ff3c55de03a0607900aa2650285ff31c094e`（=D45 物理件实算，对照实测相等）
- 后果：`PdfTableFixtureTruthTest.fixtureManifestIntegrity`（逐条 SHA 断言）迁移后**必红**。
- 处置=**清单按物理实值再生**（O14 生成器 d46 化：目录自动探测对代际免疫）；非弱化断言，属清单事实修正，与 FIX-D45-001 同类连坐、同通道登记。

**F2 · 孤儿夹具**（11 件 d46-table-fixtures 无断言类承载）→ Table 4 类迁移后自动归位，孤儿态消除。

**F3 · 大写 `D45` 语义抽样**：87 处字符串字面量+注释命中，样本核验=包名/import/Javadoc 叙事/种子 ID 前缀（`d45-guard-pt` 类为小写）；骨架先例（已迁 2 guard）为 d45/D45 全替换（D46 树残留=0）→ 本迁移沿同口径：`d45→d46`、`D45→D46` 双替换；Javadoc 中指向 D45 证据档的叙事指针随之机械改写，真实归档映射以本文件为准（防"注释改写=出处造假"歧义）。

**F4 · AiConstants 位置注记**：位于 `config` 包（任务书 §3.2 未标路径，实测行号级）；`MOCK_REPLY_MARKER=[MOCK:D01]`。

## 3. KP1 终判

**PASS（带 F1 待修项）**：无表名/包名断裂；唯一断裂=夹具清单旧哈希（迁移窗口内再生即闭合，不触 H1 语义红线——修正对象是"清单对物理事实的陈述"，断言强度只增不减）。
