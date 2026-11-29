package com.zl.d46.tool;

/**
 * 工具名常量（D45 tool-catalog 冻结名，禁字面量散落）。
 *
 * <p>T1=本轮唯一实现；其余三名为 D45 目录在册的装配位预备（T2=AVAILABLE、T3/T4=MISSING），
 * 本轮不得出现其执行体（T4 库存/价格=永久 REJECT，T4-COND-6）。</p>
 */
public final class ToolNames {

    /** T1 只读设备状态投影查询（R1/NONE/DERIVED）。 */
    public static final String GET_DEVICE_STATUS = "get_device_status";

    /** T2 故障手册检索（本轮不实装，装配位预备）。 */
    public static final String SEARCH_FAULT_MANUAL = "search_fault_manual";

    /** T3 维修工单查询（本轮不实装）。 */
    public static final String QUERY_MAINTENANCE_TICKET = "query_maintenance_ticket";

    /** T4 备件查询（永久禁用面，禁止复活字段，T4-COND-6）。 */
    public static final String QUERY_SPARE_PART = "query_spare_part";

    private ToolNames() {
    }
}
