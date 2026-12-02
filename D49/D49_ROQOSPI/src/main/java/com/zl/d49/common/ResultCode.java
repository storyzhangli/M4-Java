package com.zl.d49.common;

import lombok.Getter;

/**
 * 统一业务返回码。
 *
 * <p>HTTP 层统一返回 200，调用结果通过该业务码区分，保持 {@code code/msg/data} 契约稳定。</p>
 */
@Getter
public enum ResultCode {

    /** 成功。 */
    SUCCESS(200, "success"),

    /** 请求参数校验失败（空白、超长、报文不可读等）。 */
    PARAM_INVALID(4001, "请求参数校验失败"),

    /** AI 配置/鉴权/客户端错误：缺失或占位密钥、上游 4xx（含 401）。 */
    AI_CONFIG_ERROR(5001, "AI 服务配置或鉴权异常，请检查密钥与参数配置"),

    /** AI 服务端暂不可用：上游 5xx/超时/限流且重试耗尽。 */
    AI_UNAVAILABLE(5002, "AI 服务暂不可用，请稍后重试"),

    /**
     * 数据源暂不可用（D49 授权⑥唯一新增码位，任务书 D15）：T5 库存源故障/超时经
     * {@code ToolOutcome.BACKEND_FAIL} 承载、以本码与通用 5000 分辨——「数据源故障」
     * 与「代码缺陷」不得混为同一条审计记录（H10 门禁码位前提）。
     * 已占码集 {200,4001,4030,5000,5001,5002} 避让证明见 r01\errorcode-extension.md；
     * 本码<b>禁进权限矩阵</b>（H9-②：矩阵只表达 ALLOW/DENY 判定域）。
     */
    DATA_SOURCE_UNAVAILABLE(5030, "库存数据源暂不可用，无法确认备件库存"),

    /** 未预期的系统兜底错误。 */
    SYSTEM_ERROR(5000, "系统繁忙，请稍后重试");

    private final Integer code;

    private final String msg;

    ResultCode(Integer code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}
