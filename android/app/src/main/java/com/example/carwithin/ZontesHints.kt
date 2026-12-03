package com.example.carwithin

/** 升仕 703F 弱网 / 官方 App 占端口等可操作提示。 */
internal object ZontesHints {
    const val generalReminder =
        "升仕提示：退出升仕智能；仪表停在投屏二维码连接页；手机靠近仪表；信号差时重扫码，勿同时连其他 Wi-Fi。"

    fun enrichJoinMessage(raw: String): String {
        val tip = when {
            raw.contains("被占用") || raw.contains("升仕智能") ->
                "请强停/退出「升仕智能（Zontes Smart）」后再扫码。"
            raw.contains("超时") || raw.contains("未就绪") ->
                "请确认仪表仍亮着连接页、未熄屏；手机尽量靠近；可关掉手机蜂窝数据后再试。"
            raw.contains("未检测") || raw.contains("热点") && raw.contains("失败") ->
                "请重扫码；若系统曾弹 Wi-Fi 确认请点允许；不要先连家里 Wi-Fi。"
            raw.contains("已断开") || raw.contains("链路") ->
                "热点可能漂移。请回仪表连接页重新扫码。"
            else -> null
        }
        return if (tip == null) raw else "$raw\n建议：$tip"
    }

    fun fromThrowable(message: String?): String {
        val raw = message?.takeIf { it.isNotBlank() } ?: "升仕会话失败"
        return enrichJoinMessage(raw)
    }
}
