package com.example.carwithin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarHostTest {
    @Test
    fun samsungLabelsSeparatePhonePluginFromInstrument() {
        val host = CarHost(
            CarHostKind.SAMSUNG_CARLIFE,
            CarHost.SAMSUNG_CARLINK,
            CarHost.SAMSUNG_CARLIFE,
        )
        assertEquals("准备就绪 · 三星车联", host.readyLabel)
        assertTrue(host.openHint.contains("百度 CarLife+"))
        assertTrue(host.openHint.contains("升仕 703F"))
        assertTrue(host.openHint.contains("扫码"))
        assertTrue(host.timeoutHint.contains("投屏二维码"))
        assertTrue(host.missingHint.contains("不要在仪表上找 CarLife+"))
        assertEquals("com.baidu.carlife.samsung", CarHost.SAMSUNG_CARLIFE)
    }

    @Test
    fun oppoLabelsKeepExistingWording() {
        val host = CarHost(CarHostKind.OPPO_CAR_PLUS, CarHost.OPPO_PACKAGE, "com.baidu.carlife.oppo")
        assertEquals("准备就绪 · Car+", host.readyLabel)
        assertTrue(host.waitingLabel.contains("Car+"))
    }
}
