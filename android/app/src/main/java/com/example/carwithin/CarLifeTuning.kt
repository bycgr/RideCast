package com.example.carwithin

/** 三星百度 CarLife+ 画布、帧率与重连策略（与 OPPO 默认 848×480 区分）。 */
internal object CarLifeTuning {
    val samsungPrimary = 1920 to 1080
    val samsungFallback = 1280 to 720
    const val maxRecoveriesPerMinute = 3
    const val zontesMaxFps = 30
    const val zontesBitrateCap = 2_500_000

    fun canvas(
        host: CarHost?,
        browser: Pair<Int, Int>?,
        useFallback: Boolean,
        remembered: Pair<Int, Int>? = null,
    ): Pair<Int, Int> {
        if (browser != null) return browser
        if (host?.kind != CarHostKind.SAMSUNG_CARLIFE) {
            return InstrumentOutput.WIDTH to InstrumentOutput.HEIGHT
        }
        if (useFallback) return samsungFallback
        if (remembered != null && remembered.first in 640..2560 && remembered.second in 360..1440) {
            return remembered
        }
        return samsungPrimary
    }

    fun isKnownSamsungCanvas(size: Pair<Int, Int>): Boolean =
        size == samsungPrimary || size == samsungFallback

    /** 推升仕时限制 CarLife 申请帧率，降低热点负载。 */
    fun carLifeFps(model: InstrumentModel, preferred: Int): Int {
        val base = preferred.takeIf { it in carLifeFrameRates } ?: 30
        return if (model == InstrumentModel.ZONTES_703F) base.coerceAtMost(zontesMaxFps) else base
    }

    fun instrumentProfile(model: InstrumentModel, preset: StreamProfile, preferredFps: Int, samsung: Boolean): StreamProfile {
        if (model == InstrumentModel.NINEBOT_FIVE) {
            return StreamProfile(preset.width(), preset.height(), preferredFps.coerceAtMost(30),
                preset.bitrate(), 0, StreamProfile.Scale.FIT)
        }
        if (model != InstrumentModel.ZONTES_703F) return preset
        val fps = preferredFps.coerceAtMost(zontesMaxFps)
        val bitrate = if (samsung) preset.bitrate().coerceAtMost(zontesBitrateCap) else preset.bitrate()
        return StreamProfile(preset.width(), preset.height(), fps, bitrate, preset.rotation(),
            preset.scale(), preset.codec(), preset.jpegQuality(), preset.transport())
    }
}
