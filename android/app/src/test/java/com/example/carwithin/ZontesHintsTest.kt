package com.example.carwithin

import org.junit.Assert.assertTrue
import org.junit.Test

class ZontesHintsTest {
    @Test
    fun enrichesOccupiedAndTimeout() {
        assertTrue(ZontesHints.enrichJoinMessage("升仕 TCP 10920 被占用，请退出升仕智能后重试").contains("建议"))
        assertTrue(ZontesHints.enrichJoinMessage("失败 · 加入「Dash」超时").contains("靠近"))
        assertTrue(ZontesHints.fromThrowable("会话未就绪").contains("升仕智能") ||
            ZontesHints.fromThrowable("会话未就绪").contains("建议"))
    }
}
