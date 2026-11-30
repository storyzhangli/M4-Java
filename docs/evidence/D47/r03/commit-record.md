# D47-R03 提交记录（commit-record）

远程：https://github.com/storyzhangli/M4-Java（master，**全部未 push**，按纪律仅本地提交）

| 阶段 | 完整 SHA | 标题 | 内容 |
|---|---|---|---|
| 基线锚 | `32add4ac`（R01 前置骨架链见 D47_state_R01） | — | R02 终态 `891d53036c636655067246a7f118058ac8d4bbc2` |
| ① | `1e27ddb99e15b22a1a23186d802ec98d72cf619b` | fix(D47): enforce session ownership before history access | R03-01：DeviceStatusTool requireOwnedSession 前置 + X1-X4 |
| ② | `7c2197ebd112f7cc081b14808185a467c6c270b3` | fix(D47): propagate trusted auth context through rag retrieval | R03-02/02b：显式重载双处 + viaRag 委托 + DENIED 分支 + A1-A5 |
| ③ | `7c3f73081cfe602590dd02a18665b660a837a184` | fix(D47): close tool data-source config domain and record RAG acceptance profile | R03-03：validate() fail-fast + yml 注释修正 + 构造 WARN |
| ④ | `c3b4a850e0159487818fe5c85dbce368e5306aa9` | test(D47): add tenant department device isolation matrix | R03-04：M1-M10 矩阵测试 |
| ⑤ | `0d5bf4e054255a21fcfa47500e1725e179ba7206` | test(D47): add fault manual tool calling integration evidence | IT+E2E 机器证据、harness 源归档、R03-06 guard 测试、r01 审计回写刷新（keysPerSample 22 补记） |
| ⑥ | 本提交 | docs(D47): record R03 remediation and verification evidence | r03 十文档 + state_R03 + protocol r03ScanRound 追加 |

## Compare 地址（骨架→R03 终提交）

```text
https://github.com/storyzhangli/M4-Java/compare/32add4a...<⑥短SHA>
```

⑥ 的 SHA 由本轮交付汇报与 protocol.r03ScanRound.commits 尾部记录（本文件无法包含自身所属
提交的哈希，属 Git 结构性事实，非遗漏）。

## 提交纪律自查

- `git status --porcelain`（⑤ 后）= 空；temp_docs 按 .gitignore 惯例不入库。
- `git diff --check` 无空白错误。
- 每提交内容与标题一致；未将 D48 事项（端点接线等）夹带提交。
- 未修改 D46；pom 零变更；R01/R02 冻结值零回改（protocol 追加式更新）。
