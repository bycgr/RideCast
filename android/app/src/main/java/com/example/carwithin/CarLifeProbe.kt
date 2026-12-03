package com.example.carwithin

import android.content.Context
import java.net.InetSocketAddress
import java.net.Socket

/** 本机 CarLife 插件与回环端口探测，供诊断页展示。 */
internal object CarLifeProbe {
    private val ports = intArrayOf(7240, 8240, 9240, 9340)

    fun lines(context: Context, state: ProjectionState): List<String> {
        val host = CarHost.detect(context)
        val pm = context.packageManager
        val out = ArrayList<String>(12)
        out += when (host?.kind) {
            CarHostKind.SAMSUNG_CARLIFE -> "宿主：三星车联 · 百度 CarLife+"
            CarHostKind.OPPO_CAR_PLUS -> "宿主：OPPO / 一加 Car+"
            null -> "宿主：未检测到兼容车联组件"
        }
        CarLinkCatalog.inventoryLines(context).forEach { out += it }
        if (host?.kind == CarHostKind.SAMSUNG_CARLIFE) {
            out += "三星车联：" + installedLabel(CarHost.installed(pm, CarHost.SAMSUNG_CARLINK))
            out += "百度 CarLife+ 插件：" + installedLabel(CarHost.installed(pm, CarHost.SAMSUNG_CARLIFE))
        }
        out += "会话：" + if (state.carLifeRunning) "运行中" else "未启动"
        out += "画面：" + if (state.carLifeRunning) {
            if (state.source.contains("FPS") || state.width > 0) "${state.width}×${state.height} · ${state.source}"
            else state.source
        } else "—"
        val open = ports.filter { portOpen(it) }
        out += if (open.isEmpty()) "本机端口：7240/8240/9240/9340 均未开放（插件可能未拉起）"
        else "本机端口已开放：" + open.joinToString("、")
        out += "仪表：" + if (state.connected) state.connection else "未连接"
        out += "电池优化：" + if (BackgroundGuard.ignoringOptimizations(context)) "已忽略（推荐）" else "未忽略 · 三星建议关闭"
        out += "会话相位：" + when (state.sessionPhase()) {
            SessionPhase.IDLE -> "空闲"
            SessionPhase.INSTRUMENT_ONLY -> "仅仪表"
            SessionPhase.CARLIFE_ONLY -> "仅 CarLife"
            SessionPhase.LINKED -> "双通"
        }
        val prefs = context.getSharedPreferences("projection", Context.MODE_PRIVATE)
        val mw = prefs.getInt("samsung_carlife_w", 0)
        val mh = prefs.getInt("samsung_carlife_h", 0)
        out += if (mw > 0 && mh > 0) "三星画布记忆：${mw}×${mh}" else "三星画布记忆：无"
        return out
    }

    private fun installedLabel(ok: Boolean) = if (ok) "已安装" else "未安装"

    private fun portOpen(port: Int): Boolean = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress("127.0.0.1", port), 200)
            true
        }
    }.getOrDefault(false)
}
