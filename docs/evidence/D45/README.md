# docs/evidence/D45 — 证据目录基线声明（2026-11-28）

## 目录性质二分（防止 D44/D45 语义混杂）

| 子路径 | 性质 | 说明 |
|---|---|---|
| 本目录下 **除 `r01\`、`iteration_records\D45_state_R01.md` 外的全部内容** | **D44 收官材料迁移归档**（原件） | 随 M4 骨架提交 `1575f0a` 从 M3-Java D44 仓整体迁入；其中 `freeze-manifest.json`（锚 498d48f、d44 路径）**在 M4 仓 git 不可复验、SHA 恒等 0/352，仅存档不生效**；`freeze-verify.json` 的 checked=387/drift=0 是 **M3 事实**，不得复用为 D45 结论；`iteration_records\D45_state_R01.md` 文件名虽为 D45 但**内容标题为 D44**，是迁移原件，D45 R01 真实状态文件见下 |
| `r01\` | **D45 R01 设计评审轮交付**（2026-11-28 起） | 工具目录/Schema/矩阵/预算/审计/评审决议 + `freeze-manifest-d45.json`（M4 新锚权威）+ `freeze-verify.json`（本轮复算） |
| `iteration_records\` 内 D45 标题新件 | D45 R01 状态文件 | 内部标题必须为 **D45**；D44 原件保留原名不覆盖 |

## M4 冻结权威链

- git 锚：`1575f0a`（父 `7c6e8c2`）；跨仓等价用归一化哈希（d45→d44 替换后与 M3 manifest 比对），见 `r01\normalized-hash-proof.txt`。
- 文件面权威：`r01\freeze-manifest-d45.json`（anchorCommit=1575f0a + FIX-D45-001 改名后实态，main 352 / test 35）。
- 基线缺陷修复：FIX-D45-001（夹具目录/文件 d44→d45 改名，用户裁决方案 B，验证 115/115+6/6），见 `fixes\fix-registry.jsonl`。

## 引用纪律

后续 Dxx 轮引用本目录数字前，先确认所在子树是「D44 归档」还是「D45 实产」，两者口径独立、不得互算。

## 状态文件指针（C20 冲突条款裁决）

- **D45 R01 权威状态** = `iteration_records\D45_R01_state.md`（内部标题 D45）。
- `iteration_records\D45_state_R01.md` = **D44 原件**（内容标题 D44）——因 §6 Git 规则「D44 归档证据不覆盖、不改名」与任务书 #13 路径要求冲突，按归档保护条款优先保留原样；两文件关系以此声明为准。
