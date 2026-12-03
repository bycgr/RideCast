package com.example.carwithin

/** 升仕扫码 / 热点连接失败分类，统一文案前缀便于对照日志。 */
internal enum class InstrumentJoinError {
    WRONG_MODEL,
    ALREADY_LINKED,
    BUSY,
    NEED_MANUAL_WIFI,
    QR_INVALID,
    QR_NO_PASSWORD,
    NO_ADDRESS,
    WIFI_REJECTED,
    REQUEST_FAILED,
    TIMEOUT,
    HOTSPOT_MISSING,
}

internal fun InstrumentJoinError.message(ssid: String? = null, detail: String? = null): String {
    val name = ssid?.takeIf { it.isNotBlank() }?.let { "「$it」" }.orEmpty()
    val raw = when (this) {
        InstrumentJoinError.WRONG_MODEL -> "失败 · 当前输出不是升仕 703F"
        InstrumentJoinError.ALREADY_LINKED -> "失败 · 仪表已连接，请先断开再扫码"
        InstrumentJoinError.BUSY -> "失败 · 正在连接中，请稍候"
        InstrumentJoinError.NEED_MANUAL_WIFI ->
            "失败 · 系统过旧，请手动加入热点$name 后点「使用当前 Wi-Fi 热点（AP）」"
        InstrumentJoinError.QR_INVALID ->
            "失败 · 二维码无效。请扫仪表连接页投屏码，不要扫车辆信息码"
        InstrumentJoinError.QR_NO_PASSWORD ->
            "失败 · 二维码无密码。请在系统 Wi-Fi 加入$name 后点「使用当前 Wi-Fi 热点（AP）」"
        InstrumentJoinError.NO_ADDRESS ->
            "失败 · 已加入$name，但未读到仪表地址，请重试扫码或确认仪表仍在连接页"
        InstrumentJoinError.WIFI_REJECTED ->
            "失败 · 系统未批准加入$name（可能点了取消）。可再扫一次，或手动加热点后点当前 AP"
        InstrumentJoinError.REQUEST_FAILED ->
            "失败 · 无法请求仪表 Wi-Fi${detail?.let { "：$it" } ?: ""}"
        InstrumentJoinError.TIMEOUT ->
            "失败 · 加入$name 超时。请确认仪表停在投屏二维码页且未连升仕智能"
        InstrumentJoinError.HOTSPOT_MISSING ->
            "失败 · 未检测到升仕热点。请先扫码/粘贴二维码，或在系统 Wi-Fi 加入后再点当前 AP"
    }
    return ZontesHints.enrichJoinMessage(raw)
}
