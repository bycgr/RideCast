package com.example.carwithin

import android.content.Context
import android.content.pm.PackageManager

/** 已安装车联盘点：可本机投屏的宿主 + 仅能连仪表、不能收 CarLife 的品牌车联。 */
internal data class UnsupportedCarLink(
    val product: String,
    val packageName: String,
) {
    val notice: String
        get() = "已检测到$product（$packageName）。可尝试连升仕 703F，但不支持本机 CarLife/ICCOA 投导航。"
}

internal object CarLinkCatalog {
    private val unsupported = listOf(
        "com.miui.carlink" to "小米 CarWith",
        "com.vivo.car.networking" to "vivo Jovi InCar",
        "com.vivo.carlauncher" to "vivo 车联",
        "com.hihonor.auto" to "荣耀车联",
    )

    fun unsupportedInstalled(context: Context): List<UnsupportedCarLink> {
        val pm = context.packageManager
        return unsupported.mapNotNull { (pkg, name) ->
            if (CarHost.installed(pm, pkg) || CarHost.launchable(pm, pkg)) UnsupportedCarLink(name, pkg)
            else null
        }
    }

    fun homeNotice(context: Context): String? {
        val host = CarHost.detect(context)
        val others = unsupportedInstalled(context)
        return when {
            host != null && others.isEmpty() -> null
            host != null && others.isNotEmpty() ->
                "另检测到：" + others.joinToString("、") { it.product } +
                    "。本机投屏仍只用 ${host.kind.label}；那些车联不能当 RideCast 画面源。"
            host == null && others.isNotEmpty() ->
                others.joinToString("\n") { it.notice } +
                    "\n请使用 OPPO/一加 Car+ 或国行三星百度 CarLife+ 手机投导航；本机仍可只连 703F 测图。"
            host == null ->
                "未检测到 OPPO/一加 Car+ 或三星百度 CarLife+。可连升仕仪表测图，但不能本机投导航。"
            else -> null
        }
    }

    fun inventoryLines(context: Context): List<String> {
        val host = CarHost.detect(context)
        val lines = ArrayList<String>()
        lines += "可用本机源：" + (host?.kind?.label ?: "无")
        val others = unsupportedInstalled(context)
        if (others.isEmpty()) lines += "其他车联：未检测到小米/vivo/荣耀"
        else others.forEach { lines += "其他车联：${it.product}（不可作本机源）" }
        return lines
    }
}
