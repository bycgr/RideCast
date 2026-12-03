package com.example.carwithin

import org.junit.Assert.assertTrue
import org.junit.Test

class CarLinkCatalogTest {
    @Test
    fun unsupportedNoticeMentions703FAndNoNav() {
        val notice = UnsupportedCarLink("小米 CarWith", "com.miui.carlink").notice
        assertTrue(notice.contains("CarWith"))
        assertTrue(notice.contains("703F"))
        assertTrue(notice.contains("不支持"))
    }
}
