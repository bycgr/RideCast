package com.example.carwithin

/** 本机 CarLife 与仪表的组合状态，驱动首页文案与按钮。 */
internal enum class SessionPhase {
    IDLE,
    INSTRUMENT_ONLY,
    CARLIFE_ONLY,
    LINKED,
}

internal fun ProjectionState.sessionPhase(): SessionPhase = when {
    carLifeRunning && connected -> SessionPhase.LINKED
    carLifeRunning -> SessionPhase.CARLIFE_ONLY
    connected || connecting -> SessionPhase.INSTRUMENT_ONLY
    else -> SessionPhase.IDLE
}

internal fun SessionPhase.statusLabel(state: ProjectionState, hostReady: String?): String = when (this) {
    SessionPhase.LINKED -> "双通 · CarLife + 仪表"
    SessionPhase.CARLIFE_ONLY -> state.source.ifBlank { "仅本机 CarLife" }
    SessionPhase.INSTRUMENT_ONLY ->
        if (state.connecting) state.connection.ifBlank { "正在连接仪表…" }
        else "仅仪表 · ${state.connection}"
    SessionPhase.IDLE -> hostReady ?: "未连接"
}

internal fun SessionPhase.carLifeButtonLabel(running: Boolean): String = when {
    running -> "停止 CarLife"
    this == SessionPhase.INSTRUMENT_ONLY -> "启动 CarLife（仪表已连接）"
    else -> "启动本机 CarLife"
}

internal fun SessionPhase.homeGuide(model: InstrumentModel, host: CarHost?): String {
    val base = when (host?.kind) {
        CarHostKind.SAMSUNG_CARLIFE -> when (model) {
            InstrumentModel.ZONTES_703F -> when (this) {
                SessionPhase.IDLE ->
                    "升仕 703F：先到输出设置扫码连仪表，再用动态测试图确认，最后回首页启动 CarLife。"
                SessionPhase.INSTRUMENT_ONLY ->
                    "仪表已连接。建议先发动态测试图，确认仪表出画后再启动本机 CarLife。"
                SessionPhase.CARLIFE_ONLY ->
                    "本机 CarLife 已通。请到输出设置扫码连接升仕仪表，再投送画面。"
                SessionPhase.LINKED ->
                    "CarLife 与升仕仪表均已连接。可全屏预览，或确认仪表正在显示导航画面。"
            }
            else -> when (this) {
                SessionPhase.IDLE ->
                    "检测到三星百度 CarLife+。先在输出设置连接仪表，再启动本机 CarLife。"
                SessionPhase.INSTRUMENT_ONLY ->
                    "仪表已连接，可启动本机 CarLife 并向仪表投送。"
                SessionPhase.CARLIFE_ONLY ->
                    "本机 CarLife 已通。请在输出设置连接仪表后投送。"
                SessionPhase.LINKED ->
                    "CarLife 与仪表均已连接。"
            }
        }
        CarHostKind.OPPO_CAR_PLUS -> when (this) {
            SessionPhase.IDLE -> "使用手机自带的兼容车联组件运行 CarLife，并在本机查看画面。"
            SessionPhase.INSTRUMENT_ONLY -> "仪表已连接，可启动本机 CarLife。"
            SessionPhase.CARLIFE_ONLY -> "本机 CarLife 已通。可在输出设置连接仪表并投送。"
            SessionPhase.LINKED -> "CarLife 与仪表均已连接。"
        }
        null -> "需要 OPPO/一加 Car+，或国行三星车联中的百度 CarLife+。"
    }
    return base
}

internal fun SessionPhase.outputActionHint(model: InstrumentModel): String? {
    if (model != InstrumentModel.ZONTES_703F) return null
    return when (this) {
        SessionPhase.IDLE -> "下一步：扫码或粘贴仪表投屏二维码。"
        SessionPhase.INSTRUMENT_ONLY -> "下一步：动态测试图确认后，回首页启动 CarLife。"
        SessionPhase.CARLIFE_ONLY -> "下一步：扫码连接升仕热点，再点「投送 CarLife」。"
        SessionPhase.LINKED -> "双通中。若仪表无画，可停投屏后重发测试图或 CarLife。"
    }
}
