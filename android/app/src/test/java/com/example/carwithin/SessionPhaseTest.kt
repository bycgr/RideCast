package com.example.carwithin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionPhaseTest {
    @Test
    fun derivesFourPhases() {
        assertEquals(SessionPhase.IDLE, ProjectionState().sessionPhase())
        assertEquals(SessionPhase.INSTRUMENT_ONLY, ProjectionState(connected = true).sessionPhase())
        assertEquals(SessionPhase.INSTRUMENT_ONLY, ProjectionState(connecting = true).sessionPhase())
        assertEquals(SessionPhase.CARLIFE_ONLY, ProjectionState(carLifeRunning = true).sessionPhase())
        assertEquals(
            SessionPhase.LINKED,
            ProjectionState(carLifeRunning = true, connected = true).sessionPhase(),
        )
    }

    @Test
    fun buttonAndZontesHintsFollowPhase() {
        assertEquals("启动本机 CarLife", SessionPhase.IDLE.carLifeButtonLabel(false))
        assertEquals("启动 CarLife（仪表已连接）", SessionPhase.INSTRUMENT_ONLY.carLifeButtonLabel(false))
        assertEquals("停止 CarLife", SessionPhase.LINKED.carLifeButtonLabel(true))
        assertTrue(SessionPhase.IDLE.outputActionHint(InstrumentModel.ZONTES_703F)!!.contains("扫码"))
        assertTrue(SessionPhase.LINKED.homeGuide(InstrumentModel.ZONTES_703F,
            CarHost(CarHostKind.SAMSUNG_CARLIFE, CarHost.SAMSUNG_CARLINK)).contains("均已连接"))
    }
}
