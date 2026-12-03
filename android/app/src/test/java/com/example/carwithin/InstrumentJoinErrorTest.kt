package com.example.carwithin

import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentJoinErrorTest {
    @Test
    fun messagesStayClassified() {
        assertTrue(InstrumentJoinError.QR_INVALID.message().startsWith("失败 ·"))
        assertTrue(InstrumentJoinError.WIFI_REJECTED.message("Dash").contains("Dash"))
        assertTrue(InstrumentJoinError.TIMEOUT.message("AP").contains("超时"))
        assertTrue(InstrumentJoinError.TIMEOUT.message("AP").contains("建议"))
        assertTrue(InstrumentJoinError.HOTSPOT_MISSING.message().contains("未检测"))
    }
}
