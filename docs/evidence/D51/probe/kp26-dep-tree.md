# KP26 — 依赖树留痕（本代未改 pom，触发条件不成立）

判定：**NOT RUN（触发前提未成立）+ 单侧快照 PASS**。本代零改 pom，故任务书要求的「改前/改后各一次
`dependency:tree`，归一化差异 0」退化为单侧快照留痕。快照件同目录 `kp26-dep-tree-diff.txt`（268 行）。

## 1. 命令与原始输出

命令：

```powershell
# PowerShell 7；须先设 JAVA_HOME，禁传 -Dmaven.repo.local
mvn -o -B -f D51\pom.xml -pl D51_WODAIK dependency:tree
```

原始输出（首尾与关键告警，逐字）：

```
[WARNING] The artifact mysql:mysql-connector-java:jar:8.0.33 has been relocated to
          com.mysql:mysql-connector-j:jar:8.0.33: MySQL Connector/J artifacts moved to
          reverse-DNS compliant Maven 2+ coordinates.
[INFO] --- dependency:3.8.1:tree (default-cli) @ D51_WODAIK ---
[INFO] org.ai.m4.qw:D51_WODAIK:jar:1.0-SNAPSHOT
[INFO] +- com.alibaba:dashscope-sdk-java:jar:2.23.6:compile
...
[INFO] BUILD SUCCESS
[INFO] Total time:  4.628 s
```

落盘：`docs/evidence/D51/probe/kp26-dep-tree-diff.txt`，268 行 / 19,330 B（去掉 Maven 页脚与首 6 行横幅后）。

## 2. pom 未被改动的实证（禁只声明「没改」）

| 文件 | 字节 | 行数 | git 状态 |
|---|---|---|---|
| `D51/pom.xml` | 6,236 | 134 | 不在 `git status --porcelain` 改动列表内 |
| `D51/D51_WODAIK/pom.xml` | 8,849 | 207 | 同上 |

本轮 `git status --porcelain` 全量 16 条目（7 个 `??` 未跟踪条目 + 9 个 `M` 修改条目），
9 个修改条目逐一点名为：`ToolDefinitionFactory.java`、`ToolExecutionService.java`、`ToolInputValidator.java`、
`ToolNames.java`、`ToolRegistry.java`、`meta/ToolDescriptor.java`、`meta/ToolRiskMetadata.java`、
`application.yml`、`src/test/resources/d51-table-fixtures/FIXTURE-SHA256.txt`——**无 pom.xml**。

`git diff --shortstat` = `9 files changed, 208 insertions(+), 9 deletions(-)`（未跟踪文件不计入 diffstat）。

## 3. 顺带复现的两条既有事实

1. **偏差 D39 存活**：`D51_WODAIK/pom.xml:73` 硬编码 `mysql:mysql-connector-java:8.0.33`，
   该坐标已被官方 relocated 到 `com.mysql:mysql-connector-j`。每次构建都会打 WARNING。
   本代未改（属未授权项，且改动即动依赖版本，须按 L2 三条约束走 dependency:tree 前后对照）。
2. **velocity 版本位**：`D51_WODAIK/pom.xml:47` 记 velocity 2.3，与主源码无冲突。

## 4. 若下代要改 pom，本件即是「改前」基线

按用户 2026-12-03 的 pom 解禁裁决：允许需求驱动地增删依赖，但须
①写明触发理由 ②禁无理由升级大版本、禁散落硬编码版本（沿用 `spring-ai-bom` 统一治理）
③改动前后各跑一次 `dependency:tree` 留痕对照。本件提供「改前」一侧，
「改后」一侧须由实际改动轮补齐，归一化比对须排除 Maven 页脚与 `Total time` / `Finished at` 行
（D50 seq=18 口径）。
