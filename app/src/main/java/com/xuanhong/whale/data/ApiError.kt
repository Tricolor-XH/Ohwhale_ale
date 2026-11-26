package com.xuanhong.whale.data

/**
 * 请求失败的五种性质。分开的目的是让上层能判断「值不值得换条通道再试」，
 * 而不是只看 HTTP 状态码瞎猜。
 */
enum class ApiErrorKind {
    /** 非 2xx 响应 */
    HTTP,

    /** 流中返回的错误帧（服务端生成到一半报错，随后关闭连接） */
    STREAM,

    /** 请求根本没到服务端：断网、DNS、TLS、连接超时 */
    NETWORK,

    /** 连上了，但流在正常结束前断开（没有 [DONE] 也没拿到 finish_reason） */
    INTERRUPTED,

    /** 响应不符合协议：不是事件流、JSON 解析不出来、结构完全对不上 */
    PROTOCOL,
}

class ApiFailure(
    val kind: ApiErrorKind,
    override val message: String,
    val status: Int? = null,
    /** 失败前已经收到的正文，断流时用来把半截回复留住 */
    val partial: String? = null,
) : Exception(message) {

    /**
     * 换一条通道有没有可能成功。
     * 鉴权失败、欠费、限流、地址写错、服务端 5xx、网络不通都值得换；
     * 400 这类参数错误换到哪儿都一样。
     */
    val failoverWorthy: Boolean
        get() = when (kind) {
            ApiErrorKind.NETWORK -> true
            ApiErrorKind.HTTP -> status == 401 || status == 402 || status == 404 ||
                status == 429 || (status ?: 0) >= 500
            ApiErrorKind.STREAM, ApiErrorKind.INTERRUPTED, ApiErrorKind.PROTOCOL -> false
        }

    /** 给用户看的分类前缀，方便他判断是自己配置错了还是服务端抽风 */
    val label: String
        get() = when (kind) {
            ApiErrorKind.HTTP -> "请求被拒绝"
            ApiErrorKind.STREAM -> "生成中断"
            ApiErrorKind.NETWORK -> "网络不通"
            ApiErrorKind.INTERRUPTED -> "连接中断"
            ApiErrorKind.PROTOCOL -> "响应异常"
        }
}
