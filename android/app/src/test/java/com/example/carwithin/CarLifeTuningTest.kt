package com.example.carwithin

import org.junit.Assert.assertEquals
import org.junit.Test

class CarLifeTuningTest {
    @Test
    fun samsungUsesLargeThenFallbackCanvas() {
        val host = CarHost(CarHostKind.SAMSUNG_CARLIFE, CarHost.SAMSUNG_CARLINK, CarHost.SAMSUNG_CARLIFE)
        assertEquals(1920 to 1080, CarLifeTuning.canvas(host, null, false))
        assertEquals(1280 to 720, CarLifeTuning.canvas(host, null, true))
        assertEquals(1280 to 720, CarLifeTuning.canvas(host, null, false, 1280 to 720))
        assertEquals(1280 to 720, CarLifeTuning.canvas(host, null, true, 1920 to 1080))
    }

    @Test
    fun browserOverridesSamsung() {
        val host = CarHost(CarHostKind.SAMSUNG_CARLIFE, CarHost.SAMSUNG_CARLINK)
        assertEquals(960 to 540, CarLifeTuning.canvas(host, 960 to 540, false, 1920 to 1080))
    }

    @Test
    fun oppoKeepsDefaultInstrumentCanvas() {
        val host = CarHost(CarHostKind.OPPO_CAR_PLUS, CarHost.OPPO_PACKAGE)
        assertEquals(InstrumentOutput.WIDTH to InstrumentOutput.HEIGHT, CarLifeTuning.canvas(host, null, false))
    }

    @Test
    fun zontesCapsFpsAndSamsungBitrate() {
        assertEquals(30, CarLifeTuning.carLifeFps(InstrumentModel.ZONTES_703F, 60))
        assertEquals(60, CarLifeTuning.carLifeFps(InstrumentModel.NINEBOT_FIVE, 60))
        val preset = StreamProfile.zontes703f()
        val capped = CarLifeTuning.instrumentProfile(InstrumentModel.ZONTES_703F, preset, 60, true)
        assertEquals(30, capped.fps())
        assertEquals(2_500_000, capped.bitrate())
        val plain = CarLifeTuning.instrumentProfile(InstrumentModel.ZONTES_703F, preset, 30, false)
        assertEquals(preset.bitrate(), plain.bitrate())
    }
}
