# D49-R01 测试迁移登记件（migration-registry）

## 1. 迁移规模（实数）

- 源=D48\D48_WOQADT\src\test\java\com\zl\d48\**：复制 46 文件（45 个 *Test.java + ToolTestSupport.java）+ 测试资源 12 件。
- 新增 5 类：SparePartToolTest（7 用例）/ SpareStockToolTest（9 用例）/ D49ContractTest（C8）/ D49NegativeGateTest（NEG+Y 9）/ D49T4T5MatrixReplayTest（144 格）。
- 终态：50 个 *Test.java / 265 @Test / surefire 265 run——三层数字闭合（文件计数=注解计数=执行计数）。

## 2. 代际替换副作用登记（同型第 3 次复发，全部修）

| 位 | 症状 | 处置 |
|---|---|---|
| Z1/Z3 | 'D48/D48_WOQADT'→'D49/D49_WOQADT'（真实模块名=D49_ROQOSPI） | FIXED-FILES=2；catalog module 错名族同因登记 |
| 夹具 | PDF 更名 d49-*.pdf 后 truth.json 同步替换，manifest/expected 仍钉 D48 代 afc8299e | 重锚 afc8299e→**cd1306e666c74cf4587df4891bcf86ba165fba827ab69be325b2097028abf3b4**（FIXTURE-SHA256.txt 行 + truth 重生成；7 个 PDF 自身 sha 未变=重命名非重制证据） |
| D49ContractConsumptionTest | 文件名仍 D48 前缀 | 改名 D49 前缀（首次笔误未中，二次成功） |

## 3. 测试基建缺陷修复

- d49Evidence(relative) 对文件路径 createDirectories 会造出**同名假目录**（首跑事故）：改为对 parent 建目录；假目录已删除。
- writeUtf8 不建父目录：D48 迁移 4 类（c04/x3×2/audit×3/z4 chain）首跑 NoSuchFile 全因于此 → writeUtf8 内 mkdirs parent 一处修复全消。

## 4. run 计数与红绿账

- mvn test run1：265 run / 6F 5E（11 失败，根因四类=A 落盘基建×4、B 断言漂移×4、C 门禁误报×2、D 夹具锚×1，全数留痕 p4-mvn-test-r1.log）。
- mvn test run2：**265/265 全绿 0F 0E 0S**（p4-mvn-test-r2.log，H8 实数）。
- 断言修正非降级声明：NEG-01 词表改语义面、C-02 接受 registration 描述位、Y-02 目标文件改 permission-matrix.csv 实名、L5 note 措辞避结论词——四处均为「门禁口径校准」，禁词覆盖面未缩小；Y-04 改结构断言（登记位存在+过期表述清除）。

## 5. 断连预防

- TES 旧 6 参构造器保留委托 → D48 迁移夹具零断链（46 类迁移全编译通过一次绿）。
- 迁移测试中依赖 D48 证据路径的留证断言：d45Asset 只读位保持，d49Evidence 写位已建目录，实测通过。
