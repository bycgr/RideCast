package com.example.carwithin;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * EasyConn / PXC 仪表投屏二维码解析。格式对齐 iOS {@code EasyConnInstrumentQR}
 * （WIFI:、查询串、Wifi=ssid#pwd）。
 */
final class EasyConnInstrumentQR {
    final String ssid;
    /** {@code null} 表示未知；空串表示开放网络。 */
    final String password;
    final String address;
    final boolean usesWiFiDirect;

    private EasyConnInstrumentQR(String ssid, String password, String address, boolean usesWiFiDirect) {
        this.ssid = ssid;
        this.password = password;
        this.address = address;
        this.usesWiFiDirect = usesWiFiDirect;
    }

    static EasyConnInstrumentQR parse(String text) {
        if (text == null) return null;
        String raw = text.trim();
        if (raw.isEmpty() || raw.getBytes(StandardCharsets.UTF_8).length > 4096) return null;

        Map<String, String> fields;
        boolean isRide = containsIgnoreCase(raw, "_ylqx");
        if (raw.length() >= 5 && raw.substring(0, 5).equalsIgnoreCase("WIFI:")) {
            fields = wifiFields(raw.substring(5));
        } else {
            int wifiMark = indexOfIgnoreCase(raw, "Wifi=");
            if (wifiMark >= 0) {
                int nameStart = wifiMark + 5;
                int hash = raw.indexOf('#', nameStart);
                if (hash < 0) return null;
                String name = percentDecode(raw.substring(nameStart, hash));
                int amp = raw.indexOf('&', hash + 1);
                String pwdPart = amp < 0 ? raw.substring(hash + 1) : raw.substring(hash + 1, amp);
                String pwd = percentDecode(pwdPart);
                if (name == null || pwd == null) return null;
                fields = new HashMap<>();
                fields.put("ssid", name);
                fields.put("pwd", pwd);
            } else {
                int q = raw.indexOf('?');
                String query = q >= 0 ? raw.substring(q + 1) : raw;
                int hash = query.indexOf('#');
                if (hash >= 0) query = query.substring(0, hash);
                fields = new HashMap<>();
                for (String field : query.split("&")) {
                    int eq = field.indexOf('=');
                    if (eq <= 0) continue;
                    String key = percentDecode(field.substring(0, eq));
                    String value = percentDecode(field.substring(eq + 1));
                    if (key == null || value == null) return null;
                    fields.put(key.toLowerCase(Locale.US), value);
                }
            }
        }

        boolean allowsDeviceName = isRide || containsIgnoreCase(raw, "_sdk");
        if (fields.containsKey("port1") || fields.containsKey("port2")) return null;
        String ssid = fields.get("ssid");
        if (ssid == null && allowsDeviceName) {
            ssid = fields.get("name");
            if (ssid == null) ssid = fields.get("device");
        }
        if (ssid == null || ssid.isEmpty() || ssid.getBytes(StandardCharsets.UTF_8).length > 32 || hasControls(ssid)) {
            return null;
        }

        String security = fields.getOrDefault("auth", "").toLowerCase(Locale.US);
        String password = firstNonNull(fields.get("pwd"), fields.get("password"), fields.get("pass"));
        if (password != null && (password.getBytes(StandardCharsets.UTF_8).length > 63 || hasControls(password))) {
            return null;
        }
        if ("nopass".equals(security) || "open".equals(security)) password = "";

        String address = firstNonNull(fields.get("ip"), fields.get("host"));
        if (address != null && address.isEmpty()) address = null;
        if (address != null && !isPrivateIpv4(address)) return null;

        int action = 0;
        try {
            if (fields.get("action") != null) action = Integer.parseInt(fields.get("action"));
        } catch (NumberFormatException ignored) {
            action = 0;
        }
        boolean usesWiFiDirect = ssid.toUpperCase(Locale.US).startsWith("DIRECT-")
            || ((action & 8) != 0 && (action & 3) == 0)
            || (isRide && action == 0);
        return new EasyConnInstrumentQR(ssid, password, address, usesWiFiDirect);
    }

    private static Map<String, String> wifiFields(String payload) {
        Map<String, String> fields = new HashMap<>();
        StringBuilder field = new StringBuilder();
        boolean escaped = false;
        for (int i = 0; i < payload.length(); i++) {
            char character = payload.charAt(i);
            if (escaped) {
                field.append(character);
                escaped = false;
            } else if (character == '\\') {
                escaped = true;
            } else if (character == ';') {
                String item = field.toString();
                field.setLength(0);
                int colon = item.indexOf(':');
                if (colon > 0) {
                    String key = item.substring(0, colon).toUpperCase(Locale.US);
                    String value = item.substring(colon + 1);
                    if ("S".equals(key)) fields.put("ssid", value);
                    else if ("P".equals(key)) fields.put("pwd", value);
                    else if ("T".equals(key)) fields.put("auth", value);
                }
            } else {
                field.append(character);
            }
        }
        return fields;
    }

    private static boolean isPrivateIpv4(String address) {
        try {
            InetAddress parsed = InetAddress.getByName(address);
            if (!(parsed instanceof Inet4Address) || parsed.isAnyLocalAddress() || parsed.isLoopbackAddress()) {
                return false;
            }
            byte[] bytes = parsed.getAddress();
            int b0 = bytes[0] & 0xff;
            int b1 = bytes[1] & 0xff;
            int b3 = bytes[3] & 0xff;
            if (b3 == 0 || b3 == 255) return false;
            if (b0 == 10) return true;
            if (b0 == 172 && b1 >= 16 && b1 <= 31) return true;
            return b0 == 192 && b1 == 168;
        } catch (Exception e) {
            return false;
        }
    }

    private static String percentDecode(String value) {
        try {
            return java.net.URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())
                .replace("%2B", "+");
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean hasControls(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) return true;
        }
        return false;
    }

    private static boolean containsIgnoreCase(String haystack, String needle) {
        return indexOfIgnoreCase(haystack, needle) >= 0;
    }

    private static int indexOfIgnoreCase(String haystack, String needle) {
        return haystack.toLowerCase(Locale.US).indexOf(needle.toLowerCase(Locale.US));
    }

    @SafeVarargs
    private static String firstNonNull(String... values) {
        for (String value : values) if (value != null) return value;
        return null;
    }
}
