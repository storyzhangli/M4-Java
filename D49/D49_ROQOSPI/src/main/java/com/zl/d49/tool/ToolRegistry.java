package com.zl.d49.tool;

import com.zl.d49.tool.FaultManualSearchTool;
import com.zl.d49.tool.MaintenanceTicketTool;
import com.zl.d49.tool.ToolDefinitionFactory;
import com.zl.d49.tool.ToolExecutionService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 工具装配面（H9/D45 R-G2：编程式手工 Schema，禁注解式与 victools 反射生成）。
 *
 * <p>选型裁决：本仓 pom <b>无 {@code -parameters}</b>（§1.1 实扫，新增编译标志=构建变更，
 * 按 §3.6 须评审禁擅动）→ {@code MethodToolCallback} 的形参名映射在主码编译态不可依赖
 * （探针实证：退化时输入被映射为 null）。故采用任务书 §3.1 明示同样可用的备选路径
 * {@code FunctionToolCallback.builder(name, BiFunction).inputSchema(String).inputType(Type)}
 * ——{@code inputType} 仅作 Jackson 反序列化目标（record 组件名由 Jackson 原生处理，
 * 与 {@code -parameters} 无关），inputSchema 为 D45 原文逐字节。</p>
 *
 * <p>本回调是装配面产物（交 {@code ToolCallingChatOptions.toolCallbacks} 供模型协议序列化，
 * 与 L5 真实臂预备）；本轮 R01 的运行主通道 = {@link ToolExecutionService#execute}
 * （校验/剥离/审计全链），两者委托同一执行体 {@link DeviceStatusTool#query}。</p>
 */
@Configuration
public class ToolRegistry {

    @Bean
    public ToolCallback deviceStatusToolCallback(DeviceStatusTool deviceStatusTool) {
        return FunctionToolCallback
                .<DeviceStatusTool.DeviceStatusArgs, DeviceStatusTool.ExecutionOutcome>builder(
                        ToolNames.GET_DEVICE_STATUS,
                        (args, context) -> deviceStatusTool.query(args, context))
                .description(ToolDefinitionFactory.T1_DESCRIPTION)
                .inputSchema(ToolDefinitionFactory.rawT1Schema())
                .inputType(DeviceStatusTool.DeviceStatusArgs.class)
                .build();
    }

    /**
     * T2 装配（R01）：与执行体委托<b>同一入口</b> {@link FaultManualSearchTool#search}
     * （C12 双入口等价的结构前提）；inputSchema=D45 T2 原文逐字节（C04）。
     * KP6 复裁：FunctionToolCallback 为本仓 1.1.8 唯一可靠装配路径（MethodToolCallback
     * 形参绑定 null 已行为复现，且编译标志实测开启仍复现——归因与标志无关）。
     */
    @Bean
    public ToolCallback faultManualSearchToolCallback(FaultManualSearchTool faultManualSearchTool) {
        return FunctionToolCallback
                .<FaultManualSearchTool.FaultManualArgs, FaultManualSearchTool.SearchOutcome>builder(
                        ToolNames.SEARCH_FAULT_MANUAL,
                        (args, context) -> faultManualSearchTool.search(args, context))
                .description(ToolDefinitionFactory.T2_DESCRIPTION)
                .inputSchema(ToolDefinitionFactory.rawT2Schema())
                .inputType(FaultManualSearchTool.FaultManualArgs.class)
                .build();
    }

    /**
     * T3 装配：与执行体委托<b>同一入口</b> {@link MaintenanceTicketTool#query}
     * （C12 双入口等价）；inputSchema=D45 T3 原文逐字节（KP3 SHA-256 恒等冻结）。
     * 注意：装配 Bean 存在性≠启用——D6/C-5 三态开关由执行体 {@code app.tool.t3.enabled}
     * 承载（禁用态模型可见但执行层 DISABLED 显式回断，catalog failureSemantics 原文语义）。
     */
    @Bean
    public ToolCallback maintenanceTicketToolCallback(MaintenanceTicketTool maintenanceTicketTool) {
        return FunctionToolCallback
                .<MaintenanceTicketTool.TicketArgs, MaintenanceTicketTool.ExecutionOutcome>builder(
                        ToolNames.QUERY_MAINTENANCE_TICKET,
                        (args, context) -> maintenanceTicketTool.query(args, context))
                .description(ToolDefinitionFactory.T3_DESCRIPTION)
                .inputSchema(ToolDefinitionFactory.rawT3Schema())
                .inputType(MaintenanceTicketTool.TicketArgs.class)
                .build();
    }

    /**
     * T4 装配（D49 P2）：委托同一入口 {@link SparePartTool#search}（C12 双入口等价）；
     * inputSchema=D45 原文逐字节迁入（KP3 SHA 恒等冻结，H5 断言对象）。
     * 三态开关由执行体 {@code app.tool.t4.enabled}（TOOL_T4_ENABLED）承载。
     */
    @Bean
    public ToolCallback sparePartToolCallback(SparePartTool sparePartTool) {
        return FunctionToolCallback
                .<SparePartTool.SparePartArgs, SparePartTool.SearchOutcome>builder(
                        ToolNames.QUERY_SPARE_PART,
                        (args, context) -> sparePartTool.search(args, context))
                .description(ToolDefinitionFactory.T4_DESCRIPTION)
                .inputSchema(ToolDefinitionFactory.rawT4Schema())
                .inputType(SparePartTool.SparePartArgs.class)
                .build();
    }

    /**
     * T5 装配（D49 P3）：委托同一入口 {@link SpareStockTool#search}；
     * inputSchema=T5 新件（oneOf 二选一，SHA D78D384D… 台账）；
     * 开关 {@code app.tool.t5.enabled}（TOOL_T5_ENABLED）。
     */
    @Bean
    public ToolCallback spareStockToolCallback(SpareStockTool spareStockTool) {
        return FunctionToolCallback
                .<SpareStockTool.SpareStockArgs, SpareStockTool.StockOutcome>builder(
                        ToolNames.QUERY_SPARE_STOCK,
                        (args, context) -> spareStockTool.search(args, context))
                .description(ToolDefinitionFactory.T5_DESCRIPTION)
                .inputSchema(ToolDefinitionFactory.rawT5Schema())
                .inputType(SpareStockTool.SpareStockArgs.class)
                .build();
    }
}
