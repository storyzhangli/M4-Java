# KP30 裁决并发唯一胜者实测留痕（D52）

口径：同一 draft_id 并发发 N 枪 CAS，统计影响行数总和与最大并发驻留数；
对照组去掉源态谓词再跑，用两组差值证明效力来自谓词而非线程未撞上。
同步原语：CountDownLatch 起跑门 + ExecutorService + AtomicInteger 峰值计数；禁 awaitility（本仓 §5.2 明令）。

```text
2026-12-05T11:27:56.369623300Z  connected url=jdbc:mysql://127.0.0.1:3306/ai_db?<参数省略> draft.rows.before=0
2026-12-05T11:27:56.490182900Z  CN-04 wins=1 final=APPROVED
2026-12-05T11:27:56.526901500Z  CN-01 affected=1 peak=16
2026-12-05T11:27:56.574951400Z  CN-06 secondRace affected=0
2026-12-05T11:27:56.616651200Z  CN-03 peak=32
2026-12-05T11:27:56.655236700Z  CN-08 audit rows before=0 after=3
2026-12-05T11:27:56.690408400Z  CN-02 affected=16 peak=16
2026-12-05T11:27:56.738830Z  CN-07 rows before=8 after=8
2026-12-05T11:27:56.750358100Z  cleanup deleted=8
```
