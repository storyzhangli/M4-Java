package com.zl.d48.tool;

/**
 * ToolContext 受控键常量（D45 toolContextContract 四键冻结 + 登记扩展两键）。
 *
 * <p>值类型纪律：仅 AuthContext / PermissionScope / String / Long 受控类型，禁业务集合裸入；
 * 读取即判型，类型不符 fail-closed（PERMISSION_DENIED 语义）；模型同名键一律忽略；
 * SSE/异步显式快照传递，禁 ThreadLocal。</p>
 *
 * <p><b>D48-CONTRACT-EXT-2 登记</b>：TOOL_CTX_SESSION_ID / TOOL_CTX_CURRENT_MESSAGE 两键为
 * 实现轮新增（均为受控 String 类型，不违反 valueTypes 纪律），理由：T1 数据源=DERIVED 对话投影，
 * 投影重建必须有当轮消息与会话标识输入；D45 四键不含该输入则投影无源。经状态文件与协议登记，
 * 不回改 D45 冻结件。</p>
 */
public final class ToolContextKeys {

    /** 服务端授权上下文（com.zl.d48.access.AuthContext，H2 唯一身份源）。 */
    public static final String TOOL_CTX_AUTH_CONTEXT = "TOOL_CTX_AUTH_CONTEXT";

    /** 链路追踪 ID（String，与 MODEL_CALL 同链）。 */
    public static final String TOOL_CTX_TRACE_ID = "TOOL_CTX_TRACE_ID";

    /** 本次工具执行预算毫秒（Long，来源单一=装配面，禁自造键）。 */
    public static final String TOOL_CTX_DEADLINE_MS = "TOOL_CTX_DEADLINE_MS";

    /** 权限谓词代数（com.zl.d48.access.PermissionScope，第四消费点，R-G4 零新分支）。 */
    public static final String TOOL_CTX_PERMISSION_SCOPE = "TOOL_CTX_PERMISSION_SCOPE";

    /** EXT-2：会话 ID（String，投影重建输入之一）。 */
    public static final String TOOL_CTX_SESSION_ID = "TOOL_CTX_SESSION_ID";

    /** EXT-2：当轮用户消息原文（String，投影重建输入之二；不入审计，仅摘要）。 */
    public static final String TOOL_CTX_CURRENT_MESSAGE = "TOOL_CTX_CURRENT_MESSAGE";

    /**
     * H2 身份禁字段：出现在 toolInput 一律剥离忽略并记 ignoredIdentityKeys，绝不合并。
     *
     * <p><b>D48-CONTRACT-EXT-3 登记</b>：D45 冻结五禁之外追加 {@code ownerId}（R03 归属门禁
     * 语义的模型侧禁入位）与 {@code sessionId}（T3 authzRule「模型参数不含会话指针」的
     * 剥离面强制）——两键均为身份/寻址语义，剥离=忽略纪律不变；不回改 D45 冻结件，
     * 经 d48-protocol.json 与双文档登记。</p>
     */
    public static final String[] FORBIDDEN_IDENTITY_FIELDS = {
            "tenantId", "deptId", "deviceScopes", "role", "userId", "ownerId", "sessionId"
    };

    private ToolContextKeys() {
    }
}
