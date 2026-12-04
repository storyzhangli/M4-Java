package com.zl.d51.tool.draft;

/**
 * 工单草稿状态（D51 <b>H26</b> 新增封闭枚举，起步单值）。
 *
 * <p><b>为什么只有一个值</b>：本轮需求 R1 明确 T6 只产出「待审批草稿」，审批通过后的
 * 正式建单属 D45 期 D18 契约的正式工单面（本代恒禁用，且本枚举不得作为其入参）。
 * 若在本枚举里预先放 APPROVED/REJECTED，就等于在本代悄悄许诺一条不存在的审批流转，
 * 且会让「草稿面」与「正式面」的边界重新粘连（<b>H23</b> 物理分离令）。</p>
 *
 * <p>因此 <b>H26</b> 要求 {@code TicketDraftStatus.values().length == 1}：
 * 扩值须经契约评审（与 {@code ToolOutcome} 恒 7 值同族纪律），禁在实现轮顺手加值。</p>
 */
public enum TicketDraftStatus {

    /** 已落草稿台账，等待人工审批；本代唯一合法态。 */
    PENDING_APPROVAL;

    /** 字面量解析（入库值回读用）：未知值显式拒绝，禁静默回落首值。 */
    public static TicketDraftStatus fromValue(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("draft_status 不可为空");
        }
        for (TicketDraftStatus s : values()) {
            if (s.name().equals(raw)) {
                return s;
            }
        }
        throw new IllegalArgumentException("draft_status 非封闭值: " + raw);
    }
}