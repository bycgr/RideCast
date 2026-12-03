package com.example.carwithin;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.util.Base64;
import org.json.JSONObject;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.BindException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Cipher;

/** EasyConn / PXC session for 升仕 703F. The phone listens on 10920/10921/10922 and probes 10930. */
final class EasyConnConnection implements Closeable {
    private static final int PROBE = 0x70000010;
    private static final int PROBE_ACK = 0x70000011;
    private static final int SERIAL_RESULT = 0x201c0;
    private final Context context;
    private final P2pController.Route route;
    private final MirrorSession.Listener listener;
    private final List<Closeable> resources = new CopyOnWriteArrayList<>();
    private final ExecutorService threads = Executors.newCachedThreadPool();
    private final CountDownLatch identified = new CountDownLatch(1);
    private final CountDownLatch videoArrived = new CountDownLatch(1);
    private final CountDownLatch mediaStarted = new CountDownLatch(1);
    private volatile boolean closed;
    private volatile IOException failure;
    private volatile Socket video;
    private volatile InetAddress peer;
    private volatile int mediaWidth = 1024;
    private volatile int mediaHeight = 416;
    private KeyPair keys;
    private String phoneId;
    private String instrumentIdentity;
    private byte[] signedIdentity;

    EasyConnConnection(Context context, P2pController.Route route, MirrorSession.Listener listener) {
        this.context = context;
        this.route = route;
        this.listener = listener;
    }

    int mediaWidth() { return mediaWidth; }
    int mediaHeight() { return mediaHeight; }

    void start() throws Exception {
        loadIdentity();
        peer = discoverPeer();
        for (int port : new int[]{10922, 10921, 10920}) {
            ServerSocket server = track(new ServerSocket());
            server.setReuseAddress(true);
            // Network.bindSocket 只支持 Socket/DatagramSocket；监听端靠绑到 route.local() 落在仪表网卡上。
            try { server.bind(new InetSocketAddress(route.local(), port)); }
            catch (BindException e) { throw new IOException("升仕 TCP " + port + " 被占用，请退出升仕智能后重试", e); }
            threads.execute(() -> accept(server, port));
        }
        listener.stats("升仕 Wi-Fi 已连接 · 正在协商 EasyConn");
        try (Socket probe = outbound(peer, 10930)) {
            String packageName = context.getPackageName();
            probe.getOutputStream().write(TailingProtocol.message(PROBE, new JSONObject()
                .put("phoneType", "Android").put("packageName", packageName).toString()));
            probe.getOutputStream().flush();
            TailingProtocol.Message reply = TailingProtocol.read(probe.getInputStream(), true);
            if (reply.command() != PROBE_ACK || !new JSONObject(new String(reply.payload(), StandardCharsets.UTF_8)).optBoolean("status"))
                throw new IOException("仪表未接受投屏连接请求");
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!closed && failure == null && (identified.getCount() != 0 || videoArrived.getCount() != 0 || mediaStarted.getCount() != 0)) {
            if (System.nanoTime() >= deadline)
                throw new java.net.SocketTimeoutException("升仕会话未就绪，请确认仪表停在连接页并退出升仕智能");
            Thread.sleep(50);
        }
        check();
        listener.log("升仕投屏会话已就绪：" + mediaWidth + "×" + mediaHeight + "，等待逐帧请求");
    }

    void sendAvc(byte[] annexB) throws IOException {
        check();
        if (annexB.length < 5 || annexB.length > 8 * 1024 * 1024
            || annexB[0] != 0 || annexB[1] != 0 || annexB[2] != 0 || annexB[3] != 1)
            throw new IOException("H.264 帧无效");
        Socket socket = video;
        if (socket == null) throw new IOException("升仕视频通道未连接");
        socket.setSoTimeout(10_000);
        TailingProtocol.Auxiliary pull = TailingProtocol.readAuxiliary(socket.getInputStream());
        if (pull.command() != 114 || pull.payload().length != 0) throw new IOException("升仕逐帧请求格式不匹配");
        OutputStream out = socket.getOutputStream();
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(annexB.length).array());
        out.write(annexB);
        out.flush();
    }

    void cancelVideoRead() {
        Socket socket = video;
        if (socket != null) try { socket.shutdownInput(); } catch (IOException ignored) {}
    }

    @Override public void close() {
        closed = true;
        for (Closeable resource : resources) try { resource.close(); } catch (IOException ignored) {}
        threads.shutdownNow();
    }

    /** 仪表采集配置的回应：编码器字段、偶数宽高，以及配置末尾的扩展字节。 */
    static byte[] mediaReply(byte[] body) throws IOException {
        if (body.length < 4) throw new IOException("仪表媒体配置缺少尺寸");
        ByteBuffer buffer = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
        int width = buffer.getShort() & 65535;
        int height = buffer.getShort() & 65535;
        if (width < 240 || width > 1920 || height < 240 || height > 1080)
            throw new IOException("仪表媒体尺寸超出范围：" + width + "×" + height);
        width &= ~1;
        if ((height & 1) != 0) height++;
        int encoder = body.length >= 12 ? ByteBuffer.wrap(body, 8, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() : 2;
        if (encoder == 0) encoder = 2;
        ByteBuffer reply = ByteBuffer.allocate(body.length >= 30 ? 9 : 8).order(ByteOrder.LITTLE_ENDIAN);
        reply.putInt(encoder).putShort((short) width).putShort((short) height);
        if (body.length >= 30) reply.put(body[29]);
        return reply.array();
    }

    static int mediaWidth(byte[] body) throws IOException {
        byte[] reply = mediaReply(body);
        return ByteBuffer.wrap(reply, 4, 2).order(ByteOrder.LITTLE_ENDIAN).getShort() & 65535;
    }

    static int mediaHeight(byte[] body) throws IOException {
        byte[] reply = mediaReply(body);
        return ByteBuffer.wrap(reply, 6, 2).order(ByteOrder.LITTLE_ENDIAN).getShort() & 65535;
    }

    static boolean acknowledge(int command) {
        if ((command & 1) == 1) return false;
        int high = command & 0xff000000;
        if (high == 0x80000000 || high == 0x60000000) return false;
        return command != 0x00040010 && command != 0x00030020 && command != 0x00030030
            && command != 0x00030040 && command != 0x000102b0;
    }

    static String clockJson(long utcMillis, TimeZone zone) throws Exception {
        long local = utcMillis + zone.getOffset(utcMillis);
        SimpleDateFormat format = new SimpleDateFormat("dd.MM.yyyy HH:mm:ss:SSS", Locale.US);
        format.setTimeZone(zone);
        return new JSONObject().put("time", utcMillis).put("currentTime", local)
            .put("currentTimeZone", zone.getID()).put("dateTime", format.format(new Date(utcMillis))).toString();
    }

    private InetAddress discoverPeer() {
        InetAddress fallback = route.remote();
        NsdManager nsd = context.getSystemService(NsdManager.class);
        if (nsd == null) return fallback;
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<InetAddress> found = new AtomicReference<>();
        NsdManager.DiscoveryListener discovery = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String serviceType) {}
            @Override public void onDiscoveryStopped(String serviceType) { done.countDown(); }
            @Override public void onStartDiscoveryFailed(String serviceType, int errorCode) { done.countDown(); }
            @Override public void onStopDiscoveryFailed(String serviceType, int errorCode) { done.countDown(); }
            @Override public void onServiceLost(NsdServiceInfo serviceInfo) {}
            @Override public void onServiceFound(NsdServiceInfo serviceInfo) {
                nsd.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo info, int errorCode) { done.countDown(); }
                    @Override public void onServiceResolved(NsdServiceInfo info) {
                        InetAddress address = info.getHost();
                        if (address instanceof Inet4Address) found.compareAndSet(null, address);
                        done.countDown();
                    }
                });
            }
        };
        try {
            // Network 作用域发现从 API 34 起，且必须带 Executor；无该重载时退回全局发现。
            if (Build.VERSION.SDK_INT >= 34 && route.network() != null)
                nsd.discoverServices("_EasyConn._tcp.", NsdManager.PROTOCOL_DNS_SD, route.network(), Runnable::run, discovery);
            else nsd.discoverServices("_EasyConn._tcp.", NsdManager.PROTOCOL_DNS_SD, discovery);
            done.await(4, TimeUnit.SECONDS);
        } catch (Exception e) {
            listener.log("EasyConn 发现失败，改用网关 " + fallback.getHostAddress());
        } finally {
            try { nsd.stopServiceDiscovery(discovery); } catch (Exception ignored) {}
        }
        InetAddress resolved = found.get();
        if (resolved == null) {
            listener.log("EasyConn 未发现 mDNS，尝试网关 " + fallback.getHostAddress() + ":10930");
            return fallback;
        }
        listener.log("EasyConn mDNS：" + resolved.getHostAddress());
        return resolved;
    }

    private void accept(ServerSocket server, int port) {
        try {
            while (!closed) {
                Socket socket = track(server.accept());
                if (!sameHost(socket.getInetAddress(), peer) && !sameHost(socket.getInetAddress(), route.remote())) {
                    socket.close();
                    continue;
                }
                socket.setTcpNoDelay(true);
                if (port == 10920) {
                    if (video != null) { socket.close(); continue; }
                    video = socket;
                    videoArrived.countDown();
                } else threads.execute(() -> handle(socket, port));
            }
        } catch (Exception e) { fail(e); }
    }

    private void handle(Socket socket, int port) {
        try {
            if (port == 10921) media(socket);
            else control(socket);
        } catch (Exception e) { fail(e); }
    }

    private void control(Socket socket) throws Exception {
        InputStream in = socket.getInputStream();
        while (!closed) {
            TailingProtocol.Message message = TailingProtocol.read(in, true);
            int command = message.command();
            String payload = null;
            boolean reply = acknowledge(command);
            switch (command) {
                case 0x10000, 0x20000, 0x10040, 0x10690, 0x70000000 -> payload = null;
                case 0x10010 -> {
                    JSONObject info = new JSONObject(new String(message.payload(), StandardCharsets.UTF_8));
                    String huid = info.optString("HUID", info.optString("huid"));
                    if (huid.isEmpty()) throw new IOException("仪表自报身份缺少 HUID");
                    instrumentIdentity = huid;
                    payload = phoneInfo(huid);
                    identified.countDown();
                    listener.log("升仕能力已核对：" + info.optString("HUName", info.optString("huName", "-")));
                }
                case 0x103e0 -> {
                    payload = null;
                    JSONObject body = message.payload().length == 0 ? new JSONObject()
                        : new JSONObject(new String(message.payload(), StandardCharsets.UTF_8));
                    send(socket, SERIAL_RESULT, new JSONObject().put("isOk", true).put("errCode", 0).put("errMsg", "")
                        .put("id", body.optString("sn")).put("client_set", "easy_conn").toString());
                    listener.log("升仕 SN 校验已通过");
                }
                case 0x10450 -> {
                    payload = clockJson(System.currentTimeMillis(), TimeZone.getDefault());
                    listener.log("已响应升仕仪表的校时请求");
                }
                case 0x703f001 -> {
                    reply = false;
                    listener.log("升仕请求关键帧");
                }
                default -> {
                    if (reply) listener.log(String.format(Locale.US, "升仕未命名命令 0x%08x，已确认", command));
                    else listener.log(String.format(Locale.US, "升仕未命名命令 0x%08x", command));
                }
            }
            if (reply) send(socket, command + 1, payload);
        }
    }

    private void media(Socket socket) throws Exception {
        InputStream in = socket.getInputStream();
        OutputStream out = socket.getOutputStream();
        boolean configured = false;
        while (!closed) {
            TailingProtocol.Auxiliary request = TailingProtocol.readAuxiliary(in);
            switch (request.command()) {
                case 16 -> {
                    byte[] reply = mediaReply(request.payload());
                    if (!identified.await(5, TimeUnit.SECONDS)) throw new IOException("媒体配置早于有效仪表身份");
                    int width = ByteBuffer.wrap(reply, 4, 2).order(ByteOrder.LITTLE_ENDIAN).getShort() & 65535;
                    int height = ByteBuffer.wrap(reply, 6, 2).order(ByteOrder.LITTLE_ENDIAN).getShort() & 65535;
                    if (mediaStarted.getCount() == 0 && (width != mediaWidth || height != mediaHeight))
                        throw new IOException("升仕仪表在启动后更改媒体尺寸");
                    mediaWidth = width;
                    mediaHeight = height;
                    out.write(TailingProtocol.auxiliary(17, request.token(), reply));
                    out.flush();
                    configured = true;
                    listener.log("升仕媒体配置已回应：" + width + "×" + height);
                }
                case 48 -> {
                    out.write(TailingProtocol.auxiliary(49, request.token(),
                        ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(3).putInt(1).array()));
                    out.flush();
                }
                case 64 -> { out.write(TailingProtocol.auxiliary(65, request.token(), null)); out.flush(); }
                case 96 -> {
                    out.write(TailingProtocol.auxiliary(97, request.token(), "{\"state\":0}".getBytes(StandardCharsets.UTF_8)));
                    out.flush();
                }
                case 112 -> {
                    if (!configured) throw new IOException("仪表在媒体配置前请求开流");
                    out.write(TailingProtocol.auxiliary(113, request.token(), null));
                    out.flush();
                    mediaStarted.countDown();
                    listener.log("升仕要求开流，已回应");
                }
                case 114 -> { }
                default -> listener.log("升仕媒体通道暂不处理命令 " + request.command());
            }
        }
    }

    private String phoneInfo(String huid) throws Exception {
        Cipher rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        rsa.init(Cipher.ENCRYPT_MODE, keys.getPrivate());
        byte[] identity = huid.getBytes(StandardCharsets.UTF_8);
        if (identity.length > 117) throw new IOException("仪表身份长度异常");
        signedIdentity = rsa.doFinal(identity);
        return new JSONObject().put("pxcVersion", "1.0.2").put("phoneUUID", phoneId)
            .put("phoneBrand", Build.BRAND).put("phoneModel", Build.MODEL)
            .put("phoneOsVersion", Integer.toString(Build.VERSION.SDK_INT)).put("phoneOs", "Android")
            .put("package", context.getPackageName()).put("versionCode", BuildConfig.VERSION_CODE)
            .put("token", 0).put("pubkey", Base64.encodeToString(keys.getPublic().getEncoded(), Base64.NO_WRAP))
            .put("encryptedHUID", Base64.encodeToString(signedIdentity, Base64.NO_WRAP))
            .put("bluetoothName", "").put("supportH264IFrame", true).put("supportFunction", 128)
            .put("appVersionFingerPrint", "carwithin").toString();
    }

    private void loadIdentity() throws Exception {
        synchronized (EasyConnConnection.class) {
            android.content.SharedPreferences prefs = context.getSharedPreferences("easyconn_identity", Context.MODE_PRIVATE);
            String pub = prefs.getString("public", null), priv = prefs.getString("private", null);
            if (pub != null && priv != null) {
                KeyFactory factory = KeyFactory.getInstance("RSA");
                keys = new KeyPair(factory.generatePublic(new X509EncodedKeySpec(Base64.decode(pub, Base64.NO_WRAP))),
                    factory.generatePrivate(new PKCS8EncodedKeySpec(Base64.decode(priv, Base64.NO_WRAP))));
            } else {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(1024);
                keys = generator.generateKeyPair();
            }
            phoneId = prefs.getString("phone_id", null);
            if (phoneId == null) phoneId = UUID.randomUUID().toString();
            if (!prefs.edit().putString("public", Base64.encodeToString(keys.getPublic().getEncoded(), Base64.NO_WRAP))
                .putString("private", Base64.encodeToString(keys.getPrivate().getEncoded(), Base64.NO_WRAP))
                .putString("phone_id", phoneId).commit())
                throw new IOException("无法保存升仕本机身份");
        }
    }

    private void send(Socket socket, int command, String json) throws IOException {
        synchronized (socket) {
            socket.getOutputStream().write(TailingProtocol.message(command, json));
            socket.getOutputStream().flush();
        }
    }

    private Socket outbound(InetAddress host, int port) throws IOException {
        Socket socket = track(new Socket());
        if (route.network() != null) route.network().bindSocket(socket);
        socket.bind(new InetSocketAddress(route.local(), 0));
        socket.connect(new InetSocketAddress(host, port), 3000);
        socket.setSoTimeout(3000);
        return socket;
    }

    private <T extends Closeable> T track(T resource) throws IOException {
        resources.add(resource);
        if (closed) { resource.close(); throw new IOException("升仕会话已停止"); }
        return resource;
    }

    private void check() throws IOException {
        if (failure != null) throw failure;
        if (closed) throw new IOException("升仕会话已停止");
    }

    private void fail(Exception error) {
        if (!closed) {
            failure = error instanceof IOException ? (IOException) error : new IOException(error);
            listener.log("升仕会话失败：" + error.getMessage());
            close();
        }
    }

    private static boolean sameHost(InetAddress left, InetAddress right) {
        return left != null && right != null && Arrays.equals(left.getAddress(), right.getAddress());
    }
}
