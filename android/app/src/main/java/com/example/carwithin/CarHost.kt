package com.example.carwithin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/** 本机 CarLife 宿主。OPPO Car+ 与国行三星车联走同一套本机端口协议。 */
internal enum class CarHostKind(val label: String) {
    OPPO_CAR_PLUS("OPPO / 一加 Car+"),
    SAMSUNG_CARLIFE("三星车联 · 百度 CarLife+"),
}

internal data class CarHost(
    val kind: CarHostKind,
    val launcherPackage: String,
    val pluginPackage: String? = null,
    val directActivities: List<ComponentName> = emptyList(),
) {
    val readyLabel: String get() = when (kind) {
        CarHostKind.OPPO_CAR_PLUS -> "准备就绪 · Car+"
        CarHostKind.SAMSUNG_CARLIFE -> "准备就绪 · 三星车联"
    }

    val waitingLabel: String get() = when (kind) {
        CarHostKind.OPPO_CAR_PLUS -> "等待 Car+ 的本机 CarLife 连接"
        CarHostKind.SAMSUNG_CARLIFE -> "等待三星车联百度 CarLife+ 出画"
    }

    val openHint: String get() = when (kind) {
        CarHostKind.OPPO_CAR_PLUS -> "已打开 Car+，请进入 CarLife 连接界面"
        // 三星插件在手机侧；升仕等仪表没有「百度 CarLife+」，出画靠 CarWithin 本机收流。
        CarHostKind.SAMSUNG_CARLIFE -> "已检测到三星百度 CarLife+。请回到 RideCast 等待出画。升仕 703F：先扫码连仪表并测图，再开 CarLife"
    }

    val missingHint: String get() = when (kind) {
        CarHostKind.OPPO_CAR_PLUS -> "无法直接打开 Car+，请从系统车联界面手动进入 CarLife"
        CarHostKind.SAMSUNG_CARLIFE -> "请确认已安装「三星车联」与手机侧「百度 CarLife+」插件。升仕等仪表没有该应用，不要在仪表上找 CarLife+"
    }

    val timeoutHint: String get() = when (kind) {
        CarHostKind.OPPO_CAR_PLUS -> "等待 CarLife 首帧超时，请检查 Car+ 版本和车联界面"
        CarHostKind.SAMSUNG_CARLIFE -> "等待 CarLife 首帧超时。请确认手机侧三星车联百度 CarLife+ 插件可用；升仕 703F 请另在仪表连接页用投屏二维码加入热点"
    }

    companion object {
        const val OPPO_PACKAGE = "com.oplus.ocar"
        const val SAMSUNG_CARLINK = "com.samsung.android.carlink"
        const val SAMSUNG_CARLIFE = "com.baidu.carlife.samsung"

        private val oppoActivities = listOf(
            ComponentName(OPPO_PACKAGE, "$OPPO_PACKAGE.CarlifeActivity"),
        )
        private val samsungActivities = listOf(
            ComponentName(SAMSUNG_CARLINK, "com.samsung.android.carlink.ui.CarLinkSettingsActivity"),
            ComponentName(SAMSUNG_CARLINK, "com.samsung.android.carlink.ui.MainActivity"),
            ComponentName(SAMSUNG_CARLINK, "com.samsung.android.carlink.settings.CarLinkSettingsActivity"),
            ComponentName(SAMSUNG_CARLIFE, "com.baidu.carlife.samsung.CarlifeActivity"),
        )

        fun detect(context: Context): CarHost? {
            val pm = context.packageManager
            if (installed(pm, OPPO_PACKAGE) || launchable(pm, OPPO_PACKAGE)) {
                return CarHost(CarHostKind.OPPO_CAR_PLUS, OPPO_PACKAGE, "com.baidu.carlife.oppo", oppoActivities)
            }
            val carlink = installed(pm, SAMSUNG_CARLINK) || launchable(pm, SAMSUNG_CARLINK)
            val carlife = installed(pm, SAMSUNG_CARLIFE) || launchable(pm, SAMSUNG_CARLIFE)
            if (carlink || carlife) {
                return CarHost(
                    CarHostKind.SAMSUNG_CARLIFE,
                    if (carlink) SAMSUNG_CARLINK else SAMSUNG_CARLIFE,
                    if (carlife) SAMSUNG_CARLIFE else null,
                    samsungActivities,
                )
            }
            return null
        }

        fun installed(pm: PackageManager, packageName: String): Boolean =
            runCatching { pm.getPackageInfo(packageName, 0); true }.getOrDefault(false)

        fun launchable(pm: PackageManager, packageName: String): Boolean =
            pm.getLaunchIntentForPackage(packageName) != null

        fun open(context: Context, host: CarHost): Boolean {
            val pm = context.packageManager
            for (component in host.directActivities) {
                if (!installed(pm, component.packageName)) continue
                val intent = Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) return true
            }
            val launch = pm.getLaunchIntentForPackage(host.launcherPackage)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launch != null && runCatching { context.startActivity(launch) }.isSuccess) return true
            if (host.pluginPackage != null) {
                val plugin = pm.getLaunchIntentForPackage(host.pluginPackage)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (plugin != null && runCatching { context.startActivity(plugin) }.isSuccess) return true
            }
            return false
        }
    }
}
