# KP30 裁决并发唯一胜者实测留痕（D54，迁移件；取证类名仍为 D52 代原名）

口径：同一 draft_id 并发发 N 枪 CAS，统计影响行数总和与最大并发驻留数；
对照组去掉源态谓词再跑，用两组差值证明效力来自谓词而非线程未撞上。
同步原语：CountDownLatch 起跑门 + ExecutorService + AtomicInteger 峰值计数；禁 awaitility（本仓 §5.2 明令）。

```text
2026-12-07T17:08:44.075771600Z  connected url=jdbc:mysql://127.0.0.1:3306/ai_db?<参数省略> draft.rows.before=3
2026-12-07T17:08:44.143770700Z  CN-04 wins=1 final=APPROVED
2026-12-07T17:08:44.180030Z  CN-01 affected=1 peak=16
2026-12-07T17:08:44.238719900Z  CN-06 secondRace affected=0
2026-12-07T17:08:44.289757400Z  CN-03 peak=32
2026-12-07T17:08:44.326168900Z  CN-08 audit rows before=17 after=20
2026-12-07T17:08:44.362140900Z  CN-02 affected=16 peak=16
2026-12-07T17:08:44.417560800Z  CN-07 rows before=11 after=11
2026-12-07T17:08:44.427662Z  cleanup deleted=8
```
