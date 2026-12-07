# KP33 审计写失败故障注入取证（D54，迁移件；取证类名仍为 D52 代原名）

- 注入点：{@code OneTicketApprovalAuditMapper.insert} 抛异常（真上下文 + 真事务 + 真 MySQL）
- 判据（两侧都硬）：对外码非成功码，<b>且真库回查业务状态未被改写</b>；另须证明确实发起过留痕尝试，否则「零残留」是空转得来的
- 时钟：2026-12-07T17:08:35.021971800Z
- 取证类：{@code D52ApprovalRollbackTest}（6 用例）

```text
seed draftId=TD-RB-D52-8dfbb77e75134025a61645780ee17ca3 status=PENDING_APPROVAL
RB-02 status.afterRollback=PENDING_APPROVAL
seed draftId=TD-RB-D52-39e12395bf774dabbc02fa75d6ca6566 status=PENDING_APPROVAL
RB-06 denialCode=4090 facilityCode=5003
seed draftId=TD-RB-D52-9e1f209f96784317985af9a2728558de status=PENDING_APPROVAL
RB-04 status=APPROVED insertAttempts=1
seed draftId=TD-RB-D52-41e8792c8b9b4b8784271f0150c9cf6b status=PENDING_APPROVAL
RB-03 realAuditRows=0 insertAttempts=1
seed draftId=TD-RB-D52-ae28125b939c4e398e269a847eba900a status=PENDING_APPROVAL
RB-05 secondCode=4090 status=APPROVED
seed draftId=TD-RB-D52-e88408be6570405da0f9fb1a94f59d63 status=PENDING_APPROVAL
RB-01 thrown=ApprovalAuditUnavailableException
```

## 结论

- 审计设施不可用时：抛 {@code ApprovalAuditUnavailableException}，真库 {@code draft_status} 保持 {@code PENDING_APPROVAL}（RB-02），真库审计表零残留（RB-03），对外码 5003 非成功码（AP-09/AP-10）
- 业务性拒绝时：状态不改写、DENIED 留痕照常落库（RB-05），且拒绝码与设施故障码分属两族（RB-06）
- 正对照：审计可用时同一路径确实流转并留痕一次（RB-04）
