package com.example.carwithin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.WifiNetworkSpecifier
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import java.net.Inet4Address
import java.net.InetAddress
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import com.example.carwithin.vendor.carlife.CarLifeLink
import com.example.carwithin.vendor.media.H264Decoder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executors

internal val carLifeFrameRates = listOf(20, 30, 60)
private const val DEFAULT_CARLIFE_FPS = 60

internal fun browserCanvasSize(width: Int, height: Int): Pair<Int, Int>? {
    if (width !in 320..8192 || height !in 320..8192) return null
    val scale = minOf(1.0, 1920.0 / width, 1080.0 / height)
    val fittedWidth = (width * scale).toInt() and -2
    val fittedHeight = (height * scale).toInt() and -2
    return (fittedWidth to fittedHeight).takeIf { fittedWidth >= 320 && fittedHeight >= 320 }
}

internal data class ProjectionState(
    val source: String = "CarLife 未连接",
    val connection: String = "仪表未连接",
    val output: String = "投屏未开始",
    val peers: List<WifiP2pDevice> = emptyList(),
    val showAllP2pDevices: Boolean = false,
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val carLifeRunning: Boolean = false,
    val width: Int = InstrumentOutput.WIDTH,
    val height: Int = InstrumentOutput.HEIGHT,
    val outputRunning: Boolean = false,
    val testPattern: Boolean = false,
    val fps: Int = DEFAULT_CARLIFE_FPS,
    val model: InstrumentModel = InstrumentModel.NINEBOT_FIVE,
    val logs: List<String> = emptyList(),
    val browserUrl: String? = null,
    val browserSound: Boolean = false,
    val browserScreens: List<String> = emptyList(),
    val vehicleLabel: String = "",
)

class ProjectionService : Service() {
    internal inner class LocalBinder : Binder() {
        val service get() = this@ProjectionService
    }

    private val main = Handler(Looper.getMainLooper())
    private val receiver = Executors.newSingleThreadExecutor()
    private val sender = Executors.newSingleThreadExecutor()
    private val mutableState = MutableStateFlow(ProjectionState())
    internal val state = mutableState.asStateFlow()
    private val preview = VideoPreview()
    internal val batteryCard by lazy { BatteryCard(this, preview::setBatteryCard) }
    internal val batteryHistory by lazy { BatteryRideHistory(this) }
    internal val xiaoha: XiaohaBattery by lazy {
        XiaohaBattery(this) {
            val source = xiaoha.state.value
            batteryCard.read(if (source.selected != null && source.scanning) "小哈" else "", it)
            batteryHistory.read(source.selected?.let { id -> "xiaoha/$id" }.orEmpty(), it)
        }
    }
    internal val bms: BmsBattery by lazy {
        BmsBattery(this) {
            val source = bms.state.value
            batteryCard.read(source.connected.orEmpty(), it)
            batteryHistory.read(source.address.orEmpty(), it)
        }
    }
    private var previewSurface: Surface? = null
    private lateinit var p2p: P2pController
    internal lateinit var vehicleBle: NinebotVehicleBle
        private set
    private var route: P2pController.Route? = null
    private var apRoute = false
    private var apNetworkCallback: ConnectivityManager.NetworkCallback? = null
    private var apConnectGeneration = 0
    private var source: CarLifeSession? = null
    private var output: InstrumentOutput? = null
    private var browser: LanPreviewServer? = null
    @Volatile private var browserAvc: BrowserAvcFeed? = null
    private var browserUsesJpeg = false
    private var browserSizingViewer: String? = null
    private var foreground = false
    private var autoOutput = false
    private var needsVehicleNavigation = false
    private var vehicleNavigationReady = false
    private var canReconnectVehicleWifi = false
    private var pendingVehicleTarget: Target? = null
    /** 三星无首帧时改用 1280×720 重试。 */
    private var samsungCanvasFallback = false
    private var carLifeRecoveries = 0
    private var carLifeRecoveryWindowMs = 0L
    private var firstFrameTimeout: Runnable? = null
    private var keyframeNudge: Runnable? = null
    private var instrumentNetworkBound = false
    private val settings by lazy { getSharedPreferences("projection", MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()

        val savedName = settings.getString("model", null)
        val savedModel = if (savedName == "PHONE") InstrumentModel.BROWSER
            else InstrumentModel.entries.find { it.name == savedName }
        mutableState.update {
            it.copy(fps = settings.getInt("fps", DEFAULT_CARLIFE_FPS).takeIf { fps -> fps in carLifeFrameRates } ?: DEFAULT_CARLIFE_FPS,
                model = savedModel ?: it.model, browserScreens = savedBrowserScreens(),
                browserSound = settings.getBoolean("browser_sound", false),
                showAllP2pDevices = settings.getBoolean("show_all_p2p_devices", false),
                vehicleLabel = settings.getString("vehicle_label", "").orEmpty())
        }
        vehicleBle = NinebotVehicleBle(this, ::record, ::vehicleNavigationChanged)
        p2p = P2pController(this, object : P2pController.Listener {
            override fun log(message: String) = record(message)
            override fun peers(peers: List<WifiP2pDevice>) = mutableState.update { it.copy(peers = peers) }
            override fun route(next: P2pController.Route?) {
                if (apRoute || !state.value.model.isInstrument) return
                if (next != route) stopOutput()
                route = next
                mutableState.update { it.copy(
                    connected = next != null,
                    connecting = false,
                    connection = next?.let { "已连接 " + it.target().name() } ?: it.connection,
                    output = if (next == null && autoOutput) "等待连接仪表" else it.output,
                ) }
                if (next != null) {
                    val key = state.value.model.name
                    settings.edit().putString("target_name_" + key, next.target().name())
                        .putString("target_mac_" + key, next.target().mac()).apply()
                    if (needsVehicleNavigation && vehicleNavigationReady && pendingVehicleTarget == next.target()) {
                        bindVehicleTarget(next.target())
                    }
                    pendingVehicleTarget = null
                    if (autoOutput) startOutput(false)
                }
            }
            override fun connectionStatus(message: String, connecting: Boolean) {
                if (apRoute || !state.value.model.isInstrument) return
                mutableState.update { it.copy(connection = message, connecting = connecting) }
            }
        })
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "投屏会话", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onBind(intent: Intent): IBinder = LocalBinder()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            stopOutput()
            stopCarLife()
        }
        return START_NOT_STICKY
    }

    internal fun scan() {
        if (state.value.model.isInstrument && !apRoute) p2p.scan()
    }

    internal fun setShowAllP2pDevices(enabled: Boolean) {
        settings.edit().putBoolean("show_all_p2p_devices", enabled).apply()
        mutableState.update { it.copy(showAllP2pDevices = enabled) }
    }

    internal fun selectModel(model: InstrumentModel) {
        if (source != null || state.value.connecting || route != null || output != null) return
        if (state.value.model == model) return
        mutableState.update {
            it.copy(model = model, peers = emptyList(), connection = "仪表未连接", output = "投屏未开始")
        }
        settings.edit().putString("model", model.name).apply()
    }

    internal fun connect(device: WifiP2pDevice) {
        val current = state.value
        if (!current.model.matchesP2p(device.deviceName, current.showAllP2pDevices)) return
        runCatching { Target(device.deviceName.orEmpty(), device.deviceAddress.orEmpty()) }
            .onSuccess {
                if (needsVehicleNavigation && vehicleNavigationReady) pendingVehicleTarget = it
                p2p.connect(it, false)
            }
            .onFailure { record("设备缺少完整名称或地址") }
    }

    internal fun disconnect() {
        if (!apRoute) {
            p2p.disconnect()
            return
        }
        stopOutput()
        releaseApNetwork()
        apRoute = false
        route = null
        mutableState.update { it.copy(connected = false, connecting = false, connection = "仪表未连接") }
    }

    /** 扫码 / 粘贴升仕 EasyConn 二维码后加入仪表热点。 */
    internal fun connectEasyConnQr(qr: EasyConnInstrumentQR) {
        when {
            state.value.model != InstrumentModel.ZONTES_703F -> {
                failInstrumentJoin(InstrumentJoinError.WRONG_MODEL); return
            }
            route != null -> {
                failInstrumentJoin(InstrumentJoinError.ALREADY_LINKED); return
            }
            state.value.connecting -> {
                failInstrumentJoin(InstrumentJoinError.BUSY); return
            }
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> {
                failInstrumentJoin(InstrumentJoinError.NEED_MANUAL_WIFI, qr.ssid); return
            }
            qr.password == null -> {
                failInstrumentJoin(InstrumentJoinError.QR_NO_PASSWORD, qr.ssid); return
            }
        }
        val password = qr.password!!
        releaseApNetwork()
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val preferredRemote = qr.address?.let { runCatching { InetAddress.getByName(it) as? Inet4Address }.getOrNull() }
        val specifier = WifiNetworkSpecifier.Builder().setSsid(qr.ssid).also { builder ->
            if (password.isNotEmpty()) builder.setWpa2Passphrase(password)
        }.build()
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()
        val generation = ++apConnectGeneration
        mutableState.update {
            it.copy(connecting = true, connection = "正在加入仪表热点「${qr.ssid}」…")
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post {
                    if (generation != apConnectGeneration || state.value.model != InstrumentModel.ZONTES_703F) {
                        runCatching { connectivity.unregisterNetworkCallback(this) }
                        return@post
                    }
                    val properties = connectivity.getLinkProperties(network)
                    val local = properties?.linkAddresses?.firstNotNullOfOrNull { it.address as? Inet4Address }
                    val gateway = properties?.routes?.firstNotNullOfOrNull { candidate ->
                        (candidate.gateway as? Inet4Address)?.takeIf { candidate.isDefaultRoute }
                    }
                    val remote = preferredRemote ?: gateway
                    if (local == null || remote == null) {
                        runCatching { connectivity.unregisterNetworkCallback(this) }
                        if (apNetworkCallback === this) apNetworkCallback = null
                        failInstrumentJoin(InstrumentJoinError.NO_ADDRESS, qr.ssid)
                        return@post
                    }
                    apNetworkCallback = this
                    apRoute = true
                    route = P2pController.Route(null, properties.interfaceName.orEmpty(), local, remote, network)
                    bindInstrumentNetwork(network)
                    mutableState.update {
                        it.copy(connected = true, connecting = false, connection = "已连接仪表热点 · ${qr.ssid}")
                    }
                    record("升仕二维码已连上「${qr.ssid}」→ ${remote.hostAddress}")
                    if (autoOutput) startOutput(false)
                }
            }

            override fun onUnavailable() {
                main.post {
                    if (generation != apConnectGeneration) return@post
                    if (apNetworkCallback === this) apNetworkCallback = null
                    failInstrumentJoin(InstrumentJoinError.WIFI_REJECTED, qr.ssid)
                }
            }

            override fun onLost(network: Network) {
                main.post {
                    if (!apRoute || route?.network() != network) return@post
                    disconnect()
                    val tip = ZontesHints.enrichJoinMessage("升仕仪表热点已断开")
                    mutableState.update { it.copy(connection = tip) }
                    record(tip)
                }
            }
        }
        apNetworkCallback = callback
        runCatching { connectivity.requestNetwork(request, callback) }
            .onFailure { error ->
                apNetworkCallback = null
                failInstrumentJoin(InstrumentJoinError.REQUEST_FAILED, qr.ssid, error.message)
            }
        main.postDelayed({
            if (generation != apConnectGeneration || state.value.connected || !state.value.connecting) return@postDelayed
            releaseApNetwork()
            failInstrumentJoin(InstrumentJoinError.TIMEOUT, qr.ssid)
        }, 45_000L)
    }

    internal fun failInstrumentJoin(error: InstrumentJoinError, ssid: String? = null, detail: String? = null) {
        val message = error.message(ssid, detail)
        mutableState.update { it.copy(connecting = false, connection = message) }
        record(message)
    }

    private fun releaseApNetwork() {
        apConnectGeneration++
        unbindInstrumentNetwork()
        val callback = apNetworkCallback ?: return
        apNetworkCallback = null
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback) }
    }

    private fun bindInstrumentNetwork(network: Network) {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val ok = runCatching { connectivity.bindProcessToNetwork(network) }.getOrDefault(false)
        instrumentNetworkBound = ok
        if (ok) record("已将进程默认网络绑到仪表热点（本机 CarLife 仍走 127.0.0.1）")
        else record("无法绑定仪表热点为进程默认网络，出站仍按路由 bindSocket")
    }

    private fun unbindInstrumentNetwork() {
        if (!instrumentNetworkBound) return
        instrumentNetworkBound = false
        runCatching { getSystemService(ConnectivityManager::class.java).bindProcessToNetwork(null) }
    }

    internal fun connectInstrumentAp() {
        val model = state.value.model
        if (!model.supportsAp || route != null || state.value.connecting) return
        val address = model.apGateway
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val candidates = connectivity.allNetworks.mapNotNull { network ->
            if (connectivity.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) return@mapNotNull null
            val properties = connectivity.getLinkProperties(network) ?: return@mapNotNull null
            val gateway = properties.routes.firstNotNullOfOrNull { candidate ->
                val ip = candidate.gateway as? Inet4Address
                ip?.takeIf { candidate.isDefaultRoute && (address == null || ip.hostAddress == address) }
            } ?: return@mapNotNull null
            if (model.isShouqu) {
                val wifi = applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
                val ssid = runCatching { wifi.connectionInfo.ssid }.getOrNull()?.removeSurrounding("\"")
                if (!model.matches(ssid)) return@mapNotNull null
            }
            val local = properties.linkAddresses.firstNotNullOfOrNull { it.address as? Inet4Address } ?: return@mapNotNull null
            P2pController.Route(null, properties.interfaceName.orEmpty(), local, gateway, network)
        }
        val target = candidates.singleOrNull()
        if (target == null) {
            if (model == InstrumentModel.ZONTES_703F) {
                failInstrumentJoin(InstrumentJoinError.HOTSPOT_MISSING)
                return
            }
            val hint = when {
                address == null -> "请先加入 DIRECT-WJMT_ 仪表 Wi-Fi，并允许系统读取 Wi-Fi 名称"
                else -> "请先在系统 Wi-Fi 中加入对应仪表热点（网关 $address）"
            }
            mutableState.update { it.copy(connection = hint) }
            return
        }
        apRoute = true
        route = target
        target.network()?.let { bindInstrumentNetwork(it) }
        mutableState.update { it.copy(connected = true, connection = "已连接仪表热点 · AP") }
        if (autoOutput) startOutput(false)
    }

    private fun vehicleTargetKey(): String? = vehicleBle.state.value.saved?.let {
        "vehicle_route_${it.address}_${state.value.model.name}"
    }

    private fun pairedVehicleTarget(): Target? {
        val key = vehicleTargetKey() ?: return null
        val name = settings.getString(key + "_name", null) ?: return null
        val mac = settings.getString(key + "_mac", null) ?: return null
        return runCatching { Target(name, mac) }.getOrNull()
    }

    internal fun bindConnectedVehicleTarget() {
        val active = route?.target() ?: return
        if (!state.value.model.supportsVehicleBle || source != null) return
        bindVehicleTarget(active)
        record("已为当前车辆保存仪表 ${active.name()}")
    }

    private fun bindVehicleTarget(target: Target) {
        val key = vehicleTargetKey() ?: return
        settings.edit().putString(key + "_name", target.name()).putString(key + "_mac", target.mac()).apply()
    }

    internal fun selectSound(browser: Boolean) {
        if (source != null) return
        settings.edit().putBoolean("browser_sound", browser).apply()
        mutableState.update { it.copy(browserSound = browser) }
    }

    internal fun selectFps(fps: Int) {
        if (source != null || output != null || fps !in carLifeFrameRates) return
        mutableState.update { it.copy(fps = fps) }
        settings.edit().putInt("fps", fps).apply()
    }

    internal fun displayArea(model: InstrumentModel) =
        requireNotNull(model.profile).let { profile ->
            OutputDisplayArea.decode(settings.getString("output_area_${model.name}", null))
                .bounded(profile.width(), profile.height())
        }

    internal fun saveDisplayArea(model: InstrumentModel, area: OutputDisplayArea) {
        if (output != null || state.value.model != model) return
        val profile = model.profile ?: return
        val bounded = area.bounded(profile.width(), profile.height())
        settings.edit().putString("output_area_${model.name}", bounded.encode()).apply()
    }

    /**
     * @param preserveInstrument 断流恢复时为 true：不拆仪表投屏，只重拉本机 CarLife。
     * @param resetCanvas 用户手动启动时为 true，重新从三星大画布试起。
     */
    internal fun startCarLife(
        withInstrument: Boolean = false,
        canReconnect: Boolean = false,
        preserveInstrument: Boolean = false,
        resetCanvas: Boolean = true,
    ) {
        if (source != null) return
        if (!preserveInstrument && state.value.testPattern) stopOutput()
        val remembered = loadSamsungCanvas()
        if (resetCanvas) {
            // 已有成功记忆时直接用记忆尺寸；记忆若是回退分辨率则标成 fallback，避免再盲等一轮。
            samsungCanvasFallback = remembered == CarLifeTuning.samsungFallback
        }
        keepRunning()
        val browserSize = if (state.value.model == InstrumentModel.BROWSER) {
            settings.getString("browser_preferred_size", null)?.split('×')?.let { parts ->
                val width = parts.getOrNull(0)?.toIntOrNull() ?: return@let null
                val height = parts.getOrNull(1)?.toIntOrNull() ?: return@let null
                browserCanvasSize(width, height)
            }
        } else null
        val host = CarHost.detect(this)
        val canvas = CarLifeTuning.canvas(host, browserSize, samsungCanvasFallback, remembered)
        val fps = CarLifeTuning.carLifeFps(state.value.model, state.value.fps)
        clearCarLifeWatchdogs()
        val session = CarLifeSession(
            fps, canvas.first, canvas.second,
            state.value.model == InstrumentModel.BROWSER && state.value.browserSound,
        )
        source = session
        if (!preserveInstrument) {
            autoOutput = withInstrument && state.value.model.isInstrument
            needsVehicleNavigation = autoOutput && state.value.model.supportsVehicleBle && vehicleBle.state.value.saved != null
            vehicleNavigationReady = false
            canReconnectVehicleWifi = canReconnect
            pendingVehicleTarget = null
        } else if (output != null && !state.value.testPattern) {
            session.enableInstrument(true)
        }
        session.attach(previewSurface)
        val canvasNote = if (host?.kind == CarHostKind.SAMSUNG_CARLIFE) {
            " · 申请 ${canvas.first}×${canvas.second}"
        } else ""
        mutableState.update {
            it.copy(carLifeRunning = true, source = (host?.waitingLabel ?: "等待本机 CarLife 连接") + canvasNote)
        }
        if (host?.kind == CarHostKind.SAMSUNG_CARLIFE) {
            val tag = when {
                samsungCanvasFallback -> "（回退）"
                remembered == canvas -> "（记忆）"
                else -> ""
            }
            record("三星 CarLife 申请画布 ${canvas.first}×${canvas.second}$tag")
        }
        // 三星本机 CarLife 插件拉起较慢，给端口更长等待窗口。
        val connectMs = if (host?.kind == CarHostKind.SAMSUNG_CARLIFE) 75_000L else 45_000L
        val keyframeMs = if (host?.kind == CarHostKind.SAMSUNG_CARLIFE) 70_000L else 50_000L
        val timeoutMs = if (host?.kind == CarHostKind.SAMSUNG_CARLIFE) 100_000L else 75_000L
        receiver.execute { session.link.connect(connectMs) }
        if (!preserveInstrument) {
            if (needsVehicleNavigation) {
                if (vehicleBle.startNavigation()) mutableState.update { it.copy(output = "正在通过蓝牙唤醒九号仪表…") }
                else mutableState.update { it.copy(output = vehicleBle.state.value.status) }
            } else if (autoOutput) prepareInstrument(canReconnect)
        }
        if (state.value.model == InstrumentModel.BROWSER) startBrowser()
        val nudge = Runnable {
            if (source === session && !session.hasPicture) {
                receiver.execute { session.link.requestKeyframe() }
            }
        }
        keyframeNudge = nudge
        main.postDelayed(nudge, keyframeMs)
        val timeout = Runnable {
            if (source === session && !session.hasPicture) {
                onCarLifeFirstFrameTimeout(session, host)
            }
        }
        firstFrameTimeout = timeout
        main.postDelayed(timeout, timeoutMs)
    }

    private fun clearCarLifeWatchdogs() {
        firstFrameTimeout?.let { main.removeCallbacks(it) }
        keyframeNudge?.let { main.removeCallbacks(it) }
        firstFrameTimeout = null
        keyframeNudge = null
    }

    private fun onCarLifeFirstFrame(requested: Pair<Int, Int>) {
        clearCarLifeWatchdogs()
        if (CarHost.detect(this)?.kind == CarHostKind.SAMSUNG_CARLIFE) {
            saveSamsungCanvas(requested)
        }
    }

    private fun loadSamsungCanvas(): Pair<Int, Int>? {
        val width = settings.getInt("samsung_carlife_w", 0)
        val height = settings.getInt("samsung_carlife_h", 0)
        if (width !in 640..2560 || height !in 360..1440) return null
        val size = width to height
        return size.takeIf { CarLifeTuning.isKnownSamsungCanvas(it) || (width % 2 == 0 && height % 2 == 0) }
    }

    private fun saveSamsungCanvas(size: Pair<Int, Int>) {
        if (size.first !in 640..2560 || size.second !in 360..1440) return
        if (settings.getInt("samsung_carlife_w", 0) == size.first &&
            settings.getInt("samsung_carlife_h", 0) == size.second) return
        settings.edit().putInt("samsung_carlife_w", size.first).putInt("samsung_carlife_h", size.second).apply()
        record("已记住三星 CarLife 画布 ${size.first}×${size.second}，下次优先使用")
    }

    internal fun clearSamsungCanvasMemory() {
        settings.edit().remove("samsung_carlife_w").remove("samsung_carlife_h").apply()
        samsungCanvasFallback = false
        record("已清除三星 CarLife 画布记忆")
    }

    private fun onCarLifeFirstFrameTimeout(session: CarLifeSession, host: CarHost?) {
        if (host?.kind == CarHostKind.SAMSUNG_CARLIFE && !samsungCanvasFallback) {
            samsungCanvasFallback = true
            record("三星无首帧，改用 ${CarLifeTuning.samsungFallback.first}×${CarLifeTuning.samsungFallback.second} 重试")
            recoverCarLife("等待首帧超时，正在换画布重连", forceCanvasRetry = true)
            return
        }
        finishSource(session, host?.timeoutHint ?: "等待 CarLife 首帧超时，请检查系统车联界面")
    }

    /** 本机 CarLife 断流后重拉源；仪表投屏尽量保留。 */
    internal fun recoverCarLife(reason: String, forceCanvasRetry: Boolean = false) {
        val session = source ?: return
        if (!forceCanvasRetry && !allowCarLifeRecover()) {
            finishSource(session, "$reason（重连次数过多，已停止）")
            return
        }
        val keepInstrument = output != null && !state.value.testPattern
        val keepAuto = autoOutput
        record("CarLife 恢复：$reason" + if (keepInstrument) " · 保留仪表投屏" else "")
        finishSource(session, reason, preserveInstrument = keepInstrument)
        main.postDelayed({
            if (source != null) return@postDelayed
            startCarLife(
                withInstrument = keepInstrument || keepAuto,
                canReconnect = false,
                preserveInstrument = keepInstrument,
                resetCanvas = false,
            )
        }, 600L)
    }

    private fun allowCarLifeRecover(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - carLifeRecoveryWindowMs > 60_000L) {
            carLifeRecoveryWindowMs = now
            carLifeRecoveries = 0
        }
        if (carLifeRecoveries >= CarLifeTuning.maxRecoveriesPerMinute) return false
        carLifeRecoveries++
        return true
    }

    internal fun carLifeDiagnostics(): List<String> = CarLifeProbe.lines(this, state.value)

    private fun vehicleNavigationChanged(ready: Boolean, message: String) {
        if (!needsVehicleNavigation || !autoOutput || source == null) return
        vehicleNavigationReady = ready
        if (ready) {
            prepareInstrument(canReconnectVehicleWifi)
        } else {
            stopOutput(message)
            mutableState.update { it.copy(output = message) }
        }
    }

    private fun prepareInstrument(canReconnect: Boolean) {
        val vehicleTarget = if (needsVehicleNavigation) pairedVehicleTarget() else null
        if (route != null && (!needsVehicleNavigation || route?.target() == vehicleTarget)) {
            startOutput(false)
            return
        }
        val model = state.value.model
        val key = model.name
        val name = settings.getString("target_name_" + key, null)
        val mac = settings.getString("target_mac_" + key, null)
        val target = if (needsVehicleNavigation) vehicleTarget
        else if (name != null && mac != null && model.matchesP2p(name, state.value.showAllP2pDevices)) {
            runCatching { Target(name, mac) }.getOrNull()
        } else null
        val message = when {
            needsVehicleNavigation && route != null -> "当前 Wi-Fi 仪表未与此车辆关联，请断开后重新选择仪表"
            state.value.connecting -> "等待连接仪表"
            target == null && needsVehicleNavigation -> "导航已开启，请扫描并选择这辆车的 Wi-Fi 仪表"
            target == null -> "请在当前输出中选择仪表"
            !canReconnect -> "请在当前输出中授权并连接仪表"
            else -> "正在重连上次的仪表"
        }
        mutableState.update { it.copy(output = message) }
        record("CarLife 自动输出 · " + message)
        if (route == null && target != null && canReconnect && !state.value.connecting) p2p.connect(target, true)
    }

    internal fun stopCarLife() {
        samsungCanvasFallback = false
        carLifeRecoveries = 0
        source?.let { finishSource(it, "CarLife 已停止") }
    }

    private fun finishSource(session: CarLifeSession, message: String, preserveInstrument: Boolean = false) {
        if (source !== session) return
        clearCarLifeWatchdogs()
        source = null
        if (!preserveInstrument) stopBrowser()
        if (!preserveInstrument) {
            autoOutput = false
            endVehicleNavigation()
            if (!state.value.testPattern) {
                stopOutput()
                mutableState.update { it.copy(output = "投屏已停止") }
            }
        } else {
            mutableState.update { it.copy(output = "仪表仍连接 · 等待 CarLife 恢复") }
        }
        session.close()
        mutableState.update { it.copy(carLifeRunning = false, source = message) }
        record(message)
        if (!preserveInstrument) releaseForegroundIfIdle()
    }

    internal fun startOutput(testPattern: Boolean) {
        val target = route ?: return
        if (apRoute && getSystemService(ConnectivityManager::class.java).getLinkProperties(target.network()) == null) {
            disconnect()
            return
        }
        if (needsVehicleNavigation && (!vehicleNavigationReady || target.target() != pairedVehicleTarget())) return
        if ((!testPattern && source == null) || output != null) return
        keepRunning()
        lateinit var session: InstrumentOutput
        val settings = state.value
        val model = settings.model
        val preset = model.profile ?: return
        val samsung = CarHost.detect(this)?.kind == CarHostKind.SAMSUNG_CARLIFE
        val profile = CarLifeTuning.instrumentProfile(model, preset, settings.fps, samsung)
        if (model == InstrumentModel.ZONTES_703F && samsung && profile.bitrate() < preset.bitrate()) {
            record("升仕输出码率限制为 ${profile.bitrate() / 1000} kbps，减轻热点压力")
        }
        var failed: String? = null
        session = InstrumentOutput(
            this, target, profile, if (testPattern) null else preview, displayArea(model),
            onStatus = { status ->
                main.post {
                    if (output === session) mutableState.update { it.copy(output = status) }
                }
            },
            onLog = { message ->
                main.post {
                    if (output === session) {
                        val noted = if (model == InstrumentModel.ZONTES_703F &&
                            (message.contains("失败") || message.contains("占用") || message.contains("未就绪"))
                        ) ZontesHints.fromThrowable(message) else message
                        if (noted.contains("失败") || noted.contains("占用") || noted.contains("未就绪")) failed = noted
                        record(noted)
                    }
                }
            },
            onFinished = { reason ->
                main.post {
                    if (output === session) {
                        val raw = reason ?: failed ?: "仪表投屏会话已结束"
                        val message = if (model == InstrumentModel.ZONTES_703F) ZontesHints.fromThrowable(raw) else raw
                        stopOutput(message)
                        if (needsVehicleNavigation) {
                            autoOutput = false
                            endVehicleNavigation()
                        }
                    }
                }
            },
        )
        output = session
        if (!testPattern) source?.enableInstrument(true)
        mutableState.update { it.copy(
            outputRunning = true,
            testPattern = testPattern,
            output = when {
                model == InstrumentModel.NINEBOT_JPEG -> "等待九号 4.3 寸仪表回应…"
                testPattern -> "正在发送动态测试图"
                else -> "等待 CarLife 画面"
            },
        ) }
        sender.execute { session.run() }
    }

    internal fun pauseOutput() {
        autoOutput = false
        endVehicleNavigation()
        stopOutput()
    }

    private fun endVehicleNavigation() {
        if (needsVehicleNavigation) vehicleBle.stopNavigation()
        needsVehicleNavigation = false
        vehicleNavigationReady = false
        pendingVehicleTarget = null
    }

    private fun stopOutput(message: String = "投屏已停止") {
        val session = output ?: return
        output = null
        session.stop()
        source?.enableInstrument(browserUsesJpeg)
        mutableState.update { it.copy(outputRunning = false, testPattern = false, output = message) }
        releaseForegroundIfIdle()
    }

    internal fun attachPreview(surface: Surface) {
        previewSurface = surface
        source?.let { session ->
            session.attach(surface)
            receiver.execute { session.requestFrame() }
        }
    }

    internal fun setVehicleLabel(value: String) {
        val label = value.trim().take(40)
        settings.edit().putString("vehicle_label", label).apply()
        mutableState.update { it.copy(vehicleLabel = label) }
    }

    private fun savedBrowserScreens() = settings.all.entries.filter { it.key.startsWith("browser_screen_") }
        .sortedBy { it.key }.mapNotNull { it.value as? String }

    private fun recordBrowserScreen(id: String, width: Int, height: Int) {
        val canvas = browserCanvasSize(width, height)
        if (canvas != null && (browserSizingViewer == null || browserSizingViewer == id)) {
            browserSizingViewer = id
            val preferred = "${canvas.first}×${canvas.second}"
            if (settings.getString("browser_preferred_size", null) != preferred) {
                settings.edit().putString("browser_preferred_size", preferred).apply()
                record("浏览器尺寸 ${width}×${height}，下次启动 CarLife 请求 $preferred")
            }
        }
        val key = "browser_screen_$id"
        if (!settings.contains(key) && savedBrowserScreens().size >= 20) return
        val size = "${width}×${height}"
        if (settings.getString(key, null) == size) return
        settings.edit().putString(key, size).apply()
        mutableState.update { it.copy(browserScreens = savedBrowserScreens()) }
    }

    internal fun browserAddress(): Inet4Address? {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val networks = listOfNotNull(connectivity.activeNetwork) + connectivity.allNetworks
        return networks.distinct().firstNotNullOfOrNull { network ->
            if (connectivity.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) null
            else connectivity.getLinkProperties(network)?.linkAddresses?.map { it.address }
                ?.filterIsInstance<Inet4Address>()?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
        }
    }

    internal fun startBrowser() {
        val current = source ?: return
        if (state.value.model != InstrumentModel.BROWSER || browser != null) return
        val address = browserAddress()
        if (address == null) {
            record("请先加入 Wi-Fi，再启动局域网接收")
            mutableState.update { it.copy(output = "请先加入 Wi-Fi，再启动局域网接收") }
            return
        }
        try {
            val avc = BrowserAvcFeed()
            lateinit var session: LanPreviewServer
            session = LanPreviewServer(address, preview::browserFrame,
                touch = { action, x, y -> main.post { if (browser === session) touch(action, x, y) } },
                viewport = { id, w, h -> main.post { if (browser === session) recordBrowserScreen(id, w, h) } },
                frameIntervalMs = 1000L / state.value.fps,
                avc = avc,
                audio = current.browserAudio,
                requestKeyframe = { current.requestFrame() },
                enableJpeg = { main.post {
                    if (browser === session && !browserUsesJpeg) {
                        browserUsesJpeg = true
                        current.enableInstrument(true)
                        record("浏览器回退到 MJPEG")
                    }
                } },
            )
            browser = session
            browserSizingViewer = null
            browserAvc = avc
            mutableState.update { it.copy(browserUrl = session.url, output = "局域网接收已开启") }
        } catch (failure: java.io.IOException) {
            record("局域网接收启动失败：${failure.message}")
            mutableState.update { it.copy(output = "局域网接收启动失败，请检查端口 9888") }
        }
    }

    private fun stopBrowser() {
        val session = browser ?: return
        browser = null
        browserAvc = null
        browserUsesJpeg = false
        session.close()
        source?.enableInstrument(output != null && !state.value.testPattern)
        mutableState.update { it.copy(browserUrl = null) }
    }

    internal fun detachPreview(surface: Surface) {
        if (previewSurface !== surface) return
        previewSurface = null
        source?.attach(null)
    }

    internal fun touch(action: Int, x: Float, y: Float): Boolean {
        val session = source ?: return false
        val width = session.link.canvasWidth
        val height = session.link.canvasHeight
        if (!session.hasPicture || width <= 0 || height <= 0) return false
        return session.link.touch(action, (x * width).toInt(), (y * height).toInt())
    }

    internal fun record(message: String) {
        if (message.isBlank()) return
        android.util.Log.i("CarWithin", message)
        mutableState.update { it.copy(logs = (listOf(message) + it.logs).take(30)) }
    }

    private fun keepRunning() {
        if (foreground) return
        startService(Intent(this, ProjectionService::class.java))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 0, Intent(this, ProjectionService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_slideshow)
            .setContentTitle("RideCast")
            .setContentText("车联会话运行中")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "停止", stop).build())
            .build()
        startForeground(1, notification)
        foreground = true
    }

    private fun releaseForegroundIfIdle() {
        if (source == null && output == null && foreground) {
            foreground = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        batteryHistory.stop()
        stopBrowser()
        xiaoha.stop()
        bms.stopScan()
        bms.disconnect()
        output?.stop()
        output = null
        val session = source
        source = null
        session?.close()
        releaseApNetwork()
        vehicleBle.close()
        p2p.close()
        receiver.shutdownNow()
        sender.shutdown()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private inner class CarLifeSession(
        fps: Int,
        private val requestedWidth: Int,
        private val requestedHeight: Int,
        wifiSound: Boolean,
    ) : CarLifeLink.Callback, H264Decoder.Listener {
        val browserAudio = if (wifiSound) BrowserAudioFeed() else null
        private val mediaAudio = CarLifeAudio(browserAudio, navigation = false)
        private val navigationAudio = CarLifeAudio(null, navigation = true)

        override fun onAudioFormat(navigation: Boolean, rate: Int, channels: Int, format: Int) {
            (if (navigation) navigationAudio else mediaAudio).configure(rate, channels, format)
        }

        override fun onAudioFrame(navigation: Boolean, data: ByteArray, aac: Boolean) {
            (if (navigation) navigationAudio else mediaAudio).accept(data, aac)
        }

        override fun onAudioStopped(navigation: Boolean, pause: Boolean) {
            val audio = if (navigation) navigationAudio else mediaAudio
            if (pause) audio.pause() else audio.reset()
        }
        val link = CarLifeLink(this, requestedWidth, requestedHeight, fps)
        private val surfaceDecoder = SurfaceAvcDecoder(main)
        private var instrumentDecoder: H264Decoder? = null
        private var instrumentWaitingForKey = false
        private var sps: ByteArray? = null
        private var pps: ByteArray? = null
        private var received = 0L
        private var lastReceived = 0L
        private var lastRendered = 0L
        private var lastRequested = 0L
        private var width = requestedWidth
        private var height = requestedHeight
        private var lastPts = 0L
        private var lastReport = 0L
        private var closed = false
        @Volatile var hasPicture = false
            private set

        override fun onState(message: String) = dispatch {
            mutableState.update { it.copy(source = message) }
            record(message)
        }

        @Synchronized
        override fun onVideoInit(width: Int, height: Int, fps: Int) {
            if (width !in 16..3840 || height !in 16..2160) {
                dispatch { finishSource(this, "收到不支持的 CarLife 画布 " + width + "×" + height) }
                return
            }
            this.width = width
            this.height = height
            dispatch { mutableState.update { it.copy(width = width, height = height) } }
            onState("CarLife 已协商 " + width + "×" + height + " · " + fps + " FPS，等待画面")
        }

        @Synchronized
        override fun onVideoFrame(data: ByteArray, timestampSec: Long) {
            if (closed) return
            try {
                val bytes = Avc.annexB(data)
                lastPts = maxOf(lastPts + 1, SystemClock.elapsedRealtimeNanos() / 1000)
                received++
                val key = Avc.hasNal(bytes, 5)
                sps = Avc.parameterSet(bytes, 7) ?: sps
                pps = Avc.parameterSet(bytes, 8) ?: pps
                if (key && sps != null && pps != null && !hasPicture) {
                    hasPicture = true
                    dispatch {
                        onCarLifeFirstFrame(requestedWidth to requestedHeight)
                        record("CarLife 已接收首个完整关键帧")
                    }
                }
                browserAvc?.offer(bytes, key, sps, pps, width, height, lastPts)
                surfaceDecoder.feed(bytes, key, sps, pps, lastPts, width, height)
                feedInstrument(bytes, key)
                report()
            } catch (error: Exception) {
                dispatch { finishSource(this, "CarLife 视频格式异常 · " + error.message) }
            }
        }

        override fun onClosed(reason: String) = dispatch {
            if (output != null && !state.value.testPattern) recoverCarLife(reason)
            else finishSource(this, reason)
        }
        override fun onDecoderReady(width: Int, height: Int) = Unit
        override fun onDecoderError(message: String) = dispatch {
            stopOutput("仪表转码失败 · " + message)
            record(message)
        }

        override fun onBitmap(bitmap: Bitmap) = preview.update(bitmap)
        override fun onFrameRendered(totalFrames: Long, luminance: Int) = Unit

        @Synchronized
        fun attach(surface: Surface?) {
            if (!closed) surfaceDecoder.attach(surface)
        }

        fun requestFrame() {
            if (!link.isClosed) link.requestKeyframe()
        }

        @Synchronized
        fun enableInstrument(enabled: Boolean) {
            if ((instrumentDecoder != null) == enabled) return
            instrumentDecoder?.release()
            instrumentDecoder = if (enabled) H264Decoder(this) else null
            instrumentWaitingForKey = enabled
            preview.clear()
            if (enabled) receiver.execute { requestFrame() }
        }

        private fun feedInstrument(bytes: ByteArray, key: Boolean) {
            val decoder = instrumentDecoder ?: return
            var frame = bytes
            if (instrumentWaitingForKey) {
                if (!key) return
                val serial = sps ?: return
                val picture = pps ?: return
                frame = Avc.join(Avc.join(serial, picture), bytes)
                instrumentWaitingForKey = false
            }
            decoder.feed(frame, 0, frame.size, lastPts, width, height)
        }

        private fun report() {
            val now = SystemClock.elapsedRealtime()
            if (lastReport == 0L) {
                lastReport = now
                return
            }
            val duration = now - lastReport
            if (duration < 1000) return
            val rendered = surfaceDecoder.framesRendered
            val actualWidth = surfaceDecoder.width.takeIf { it > 0 } ?: width
            val actualHeight = surfaceDecoder.height.takeIf { it > 0 } ?: height
            val description = String.format(
                java.util.Locale.ROOT,
                "CarLife %d×%d · 接收 %.1f / 预览 %.1f FPS",
                actualWidth, actualHeight,
                (received - lastReceived) * 1000.0 / duration,
                (rendered - lastRendered) * 1000.0 / duration,
            )
            lastReport = now
            lastReceived = received
            lastRendered = rendered
            android.util.Log.i("CarWithinPreview", description + " · 解码输入丢帧 " + surfaceDecoder.dropped)
            dispatch { mutableState.update { it.copy(source = description, width = actualWidth, height = actualHeight) } }
            if (surfaceDecoder.needsKeyFrame && now - lastRequested >= 3000) {
                lastRequested = now
                receiver.execute { requestFrame() }
            }
        }

        private fun dispatch(block: () -> Unit) {
            main.post { if (source === this) block() }
        }

        @Synchronized
        fun close() {
            closed = true
            link.stop()
            mediaAudio.close()
            navigationAudio.close()
            surfaceDecoder.closeCodec()
            instrumentDecoder?.release()
            instrumentDecoder = null
            preview.clear()
        }
    }

    companion object {
        private const val CHANNEL = "projection"
        private const val STOP = "com.example.carwithin.STOP_PROJECTION"
    }
}
