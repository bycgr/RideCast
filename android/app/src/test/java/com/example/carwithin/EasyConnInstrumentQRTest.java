package com.example.carwithin;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EasyConnInstrumentQRTest {
    @Test
    public void parsesRideUrlWithLiteralPlus() {
        EasyConnInstrumentQR ride = EasyConnInstrumentQR.parse(
            "https://example.invalid/_ylqx?SSID=QJ%20Dash&PWD=demo+password&ip=192.168.0.1&action=0");
        assertNotNull(ride);
        assertEquals("QJ Dash", ride.ssid);
        assertEquals("demo+password", ride.password);
        assertEquals("192.168.0.1", ride.address);
        assertTrue(ride.usesWiFiDirect);
    }

    @Test
    public void parsesWifiQrEscapes() {
        EasyConnInstrumentQR wifi = EasyConnInstrumentQR.parse("WIFI:T:WPA;S:My\\;Dash;P:example\\:pass;;");
        assertNotNull(wifi);
        assertEquals("My;Dash", wifi.ssid);
        assertEquals("example:pass", wifi.password);
        assertFalse(wifi.usesWiFiDirect);
    }

    @Test
    public void parsesOpenWifi() {
        EasyConnInstrumentQR open = EasyConnInstrumentQR.parse("WIFI:T:nopass;S:OpenDash;;");
        assertNotNull(open);
        assertEquals("", open.password);
    }

    @Test
    public void missingPasswordStaysUnknown() {
        EasyConnInstrumentQR unknown = EasyConnInstrumentQR.parse("ssid=DIRECT-Dash&action=8");
        assertNotNull(unknown);
        assertNull(unknown.password);
        assertTrue(unknown.usesWiFiDirect);
    }

    @Test
    public void parsesMotoFunForm() {
        EasyConnInstrumentQR moto = EasyConnInstrumentQR.parse("Wifi=Moto%20Dash#demo%23pass");
        assertNotNull(moto);
        assertEquals("Moto Dash", moto.ssid);
        assertEquals("demo#pass", moto.password);
    }

    @Test
    public void rejectsEylinkPortsAndPublicIp() {
        assertNull(EasyConnInstrumentQR.parse("ssid=Dash&port1=8200&port2=11113"));
        assertNull(EasyConnInstrumentQR.parse("ssid=Dash&ip=8.8.8.8"));
        assertNull(EasyConnInstrumentQR.parse("https://example.invalid/download?name=App"));
    }
}
