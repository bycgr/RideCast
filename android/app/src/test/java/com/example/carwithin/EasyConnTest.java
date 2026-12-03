package com.example.carwithin;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.TimeZone;
import static org.junit.Assert.*;

public class EasyConnTest {
    @Test public void presetMatchesNegotiatedCanvas() {
        StreamProfile profile = StreamProfile.zontes703f();
        assertEquals(StreamProfile.Transport.EASYCONN_TCP, profile.transport());
        assertEquals(1024, profile.width());
        assertEquals(416, profile.height());
        assertEquals(30, profile.fps());
        assertEquals("升仕 703F（实验）", InstrumentModel.ZONTES_703F.getTitle());
        assertTrue(InstrumentModel.ZONTES_703F.getSupportsAp());
    }

    @Test public void mediaReplyUsesEncoderAndEvenSize() throws Exception {
        byte[] body = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putShort((short) 1024).putShort((short) 417).putInt(30).putInt(0).array();
        byte[] reply = EasyConnConnection.mediaReply(body);
        ByteBuffer parsed = ByteBuffer.wrap(reply).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(2, parsed.getInt());
        assertEquals(1024, parsed.getShort() & 65535);
        assertEquals(418, parsed.getShort() & 65535);
    }

    @Test public void oddCommandsAndPushesAreNotAcknowledged() {
        assertTrue(EasyConnConnection.acknowledge(0x10450));
        assertFalse(EasyConnConnection.acknowledge(0x10451));
        assertFalse(EasyConnConnection.acknowledge(0x80000010));
        assertFalse(EasyConnConnection.acknowledge(0x703f001));
    }

    @Test public void clockReplyCarriesLocalOffset() throws Exception {
        TimeZone zone = TimeZone.getTimeZone("GMT+8");
        String json = EasyConnConnection.clockJson(1_700_000_000_000L, zone);
        assertTrue(json.contains("\"time\":1700000000000"));
        assertTrue(json.contains("\"currentTimeZone\":\"GMT+08:00\""));
        assertTrue(json.contains("\"dateTime\":\"15.11.2023 06:13:20:000\""));
    }
}
