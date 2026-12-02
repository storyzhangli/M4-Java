# D49-R01 T5 库存轨实现件（t5-impl）

## 1. 存储面

- DDL：src\main\resources\db\schema-one-spare-stock.sql / schema-one-auth-principal.sql；真连执行（ddl-exec-log.txt：PRE=NONE→DDL OK×2 idempotent→POST=EXISTS×2，COLUMN_COUNT 16/9，SHOW CREATE 全对）；回滚件 ddl-rollback.sql（仅两张新表）。
- seed：6 库存样本 + 5 凭据（seed-load-log.txt：VERIFY 6/5 + 五 token sha 全列）；收尾清理 6+5 行→0 复验（cleanup-verify.txt），表结构保留。

## 2. 分层与执行体

- OneSpareStockPO（16 字段，quantity Integer NULL=未记载）→ OneSpareStockMapper → OneSpareStockService（SQL tenant eq 下推 → 行级 scope.matches 兜底 → ROW_CAP=20 截断；S-07 行序断言对象）→ SpareStockTool（210 行）。
- SpareStockTool 判定序：DISABLED 前置 → 受控臂判型 DENIED → oneOf 二重校验 4001 → 查询 → 10 字段视图；DataAccessException → BACKEND_FAIL + 5030（与 5000 分辨：5000=源不明/其他异常，5030=数据源不可用明示，S-08 用例断言）；EMPTY=200 语义（S-05）。
- 装配：ToolDefinitionFactory T5 四件套（T5_DESCRIPTION 逐字=catalog）；ToolRegistry T4/T5 @Bean×2；TES 8 参首选构造器 + invokers.put×2（旧 6 参保留防 D48 夹具断链）；T5 audit dataSource="mysql:one_spare_stock"。

## 3. 冲突裁决三段（需求① vs D45 C-6）

1. T4 按冻结 6 字段实装 + 时效 3 扩展纯增（手册摘录身份，非库存查询）。
2. NEG 负向门禁三层落地（schema/源码/出参）。
3. T5=库存语义唯一承接者，经授权②建模新表新码——C-6「需另立工具+授权建模」前置条件本轮全部满足。

## 4. 在线实证

- L5 ARM-A：真模型（deepseek-chat）库存语义→选 query_spare_stock，返回值 IN_STOCK/5 PCS/2026-12-02T15:26:17 与 seed 行逐字一致（chain-model-tool-events.jsonl，argsDigest 留痕）。
- L5 ARM-C：不存在型号→T5 两次查询（族计数 2≤3）→模型如实「查不到≠没有」，无编造（H10/H14 反证臂）。
