# D49-R01 安全审查件（security-review）

## 1. 端点盘点（三层计数制，本轮 main 树实测）

| 层 | 口径 | 实数 |
|---|---|---|
| 层1 | @(Get/Post/Put/Delete/Patch)Mapping 注解命中行 | 57 |
| 层2 | 含端点注解的 Java 文件数 | 20 |
| 层3 | requireAdmin 命中/文件 | 13 命中 / 9 文件 |

口径声明：三个数字各自成立，禁以单一数字概括"端点数"（D48 教训：历史 22 断言不实）。

## 2. ACCESS 端到端六臂（S3 实例：TOOL t3/t4/t5=true + ACCESS_ENABLED=true）

| 臂 | 输入 | 实测 | 判定 |
|---|---|---|---|
| E1 | 无 Authorization | code=4030 | fail-closed 成立 |
| E2 | Bearer TEST-TOKEN-DISABLED | code=4030 | 凭据禁用位生效（one_auth_principal status） |
| E3 | Bearer TEST-TOKEN-EXPIRED | code=4030 | 过期位生效（expires_at 判定） |
| E4 | Bearer TEST-TOKEN-USER-A | code=200 | 正常身份放行 |
| E5 | Bearer TEST-TOKEN-USER-B | code=200 | 跨租户合法身份放行（租户隔离在数据行层，不在入口层） |
| E6 | Bearer GARBAGE | code=4030 | 未知凭据拒绝 |

原件：access-e2e-arms.txt（响应原文逐字）。H14"ACCESS 端到端"达成——D48 遗留的 NOT RUN 已转正为实测。

## 3. 权限矩阵重放（D16）

- 新件 permission-matrix-t4t5-replay.csv：1 表头 + 144 行（T4/T5 × USER/ADMIN × TENANT-A/B × dept{D101,D102,*} × device{*,DEV-1,DEV-X} × 入参形态{partCode,deviceModel}）。
- 实测 vs 代数期望 mismatch=0（D49T4T5MatrixReplayTest 断言）；ALLOW 实测=105（仅观察位，禁回填断言）。
- 全件零 5030 判定值（Y-02 断言）——数据源故障码不进入 ALLOW/DENIED 判定域。
- D45 原矩阵基准 permission-matrix.csv 零触碰在册；X3 系 T3/T1 重放件重生成于 r01\verify\（9186B/9194B）。

## 4. 越权与身份纪律

- T5 行过滤唯一代数=PermissionScope.matches（tenant eq + dept + device；ADMIN tenant-bypass）；SQL 下推 + 行级兜底双层，device 位以 "*" 行哨兵豁免已登记。
- 跨租户行不可见语义=EMPTY_FILTERED（S-06 裁决：越权读取不报 4030，空结果不泄露存在性）。
- T4 corpus/rag 双路：身份校验先于检索（H3），AccessDenied 独立 catch=4030；出参 origin=MANUAL_EXCERPT 反冒充位。
- 审计事件五样例（success/denied/empty/invalid/disabled）+ L5 链 4 条 TOOL_CALL 全含 argsDigest/effectiveScopeDigest 摘要位，无明文身份键泄漏。

## 5. 凭据卫生

- 五 TEST token 的 sha-256 已落 seed-load-log.txt；表内 token_hash 存储，明文只存在于 temp 装载件。
- 收尾：两表 TEST 行清理 6+5 → count=0 复验（cleanup-verify.txt），表结构 16/9 列保留转正。
