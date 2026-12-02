package com.zl.d49.tool;

import com.zl.d49.tool.FaultManualSearchTool;

/**
 * 工具名常量（D45 tool-catalog 冻结名，禁字面量散落）。
 *
 * <p>T1（D46 实装）、T2（R01 实装）为在册执行面；其余两名为 D45 目录装配位预备
 * （T3=MISSING、T4=MISSING+永久 REJECT 字段），其执行体禁止出现（T4-COND-6）。</p>
 */
public final class ToolNames {

    /** T1 只读设备状态投影查询（R1/NONE/DERIVED）。 */
    public static final String GET_DEVICE_STATUS = "get_device_status";

    /** T2 故障手册检索（R01 实装，见 {@link FaultManualSearchTool}）。 */
    public static final String SEARCH_FAULT_MANUAL = "search_fault_manual";

    /** T3 维修工单查询（本轮不实装）。 */
    public static final String QUERY_MAINTENANCE_TICKET = "query_maintenance_ticket";

    /** T4 备件查询（永久禁用面，禁止复活字段，T4-COND-6）。 */
    public static final String QUERY_SPARE_PART = "query_spare_part";

    private ToolNames() {
    }
}
