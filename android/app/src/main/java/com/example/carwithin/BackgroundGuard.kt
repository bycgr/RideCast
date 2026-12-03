package com.example.carwithin

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** One UI / 系统省电会掐断本机 CarLife，引导用户加入白名单。 */
internal object BackgroundGuard {
    fun ignoringOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreOptimizationsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
    }

    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))

    fun samsungHint(context: Context): String? {
        if (CarHost.detect(context)?.kind != CarHostKind.SAMSUNG_CARLIFE) return null
        if (ignoringOptimizations(context)) return null
        return "建议关闭电池优化，避免 One UI 杀掉本机 CarLife 或仪表投屏"
    }
}
