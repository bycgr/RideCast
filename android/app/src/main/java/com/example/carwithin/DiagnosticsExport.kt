package com.example.carwithin

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 真车测试用诊断导出：剧本清单 + 状态 + 日志。 */
internal object DiagnosticsExport {
    private val stampFormat = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)

    fun buildReport(context: Context, state: ProjectionState): String = buildString {
        appendLine("${ProjectCredits.APP_NAME} 诊断（基于 CarWithin）")
        appendLine("时间：${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())}")
        appendLine("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("设备：${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("原作者：${ProjectCredits.ORIGINAL_AUTHOR}")
        appendLine("维护：${ProjectCredits.MAINTAINER} <${ProjectCredits.MAINTAINER_EMAIL}>")
        appendLine("仓库：${ProjectCredits.MAINTAINER_REPO}")
        appendLine()
        appendLine("## 真车剧本（请按序勾选现象）")
        appendLine("[ ] 1. 输出选升仕 703F，退出升仕智能，仪表停在投屏二维码页")
        appendLine("[ ] 2. 扫码/粘贴二维码，状态变为已连接仪表热点")
        appendLine("[ ] 3. 动态测试图在仪表出画")
        appendLine("[ ] 4. 回首页启动本机 CarLife，手机预览出画")
        appendLine("[ ] 5. 投送 CarLife，仪表显示导航/CarLife 画面")
        appendLine("[ ] 6. 灭屏或切后台 30 秒后是否仍双通/能否恢复")
        appendLine()
        appendLine("## 车联盘点")
        CarLinkCatalog.inventoryLines(context).forEach { appendLine(it) }
        appendLine()
        appendLine("## 本机诊断")
        CarLifeProbe.lines(context, state).forEach { appendLine(it) }
        appendLine()
        appendLine("## 会话")
        appendLine("输出型号：${state.model.title}")
        appendLine("相位：${state.sessionPhase()}")
        appendLine("CarLife：${state.carLifeRunning} · ${state.source}")
        appendLine("仪表：connected=${state.connected} connecting=${state.connecting} · ${state.connection}")
        appendLine("投屏：running=${state.outputRunning} test=${state.testPattern} · ${state.output}")
        appendLine("画布：${state.width}×${state.height} @ ${state.fps} FPS")
        appendLine()
        appendLine("## 连接日志（新→旧）")
        if (state.logs.isEmpty()) appendLine("（空）")
        else state.logs.asReversed().forEach { appendLine(it) }
        appendLine()
        appendLine("## 备注")
        appendLine(ZontesHints.generalReminder)
    }

    fun writeAndShareIntent(context: Context, state: ProjectionState): Intent {
        val directory = File(context.cacheDir, "diagnostics")
        check(directory.isDirectory || directory.mkdirs()) { "无法创建诊断目录" }
        val file = File(directory, "carwithin-diag-${stampFormat.format(Date())}.txt")
        file.writeText(buildReport(context, state), Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "RideCast 诊断 ${BuildConfig.VERSION_NAME}")
            putExtra(Intent.EXTRA_TEXT, file.readText())
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newUri(context.contentResolver, "diagnostics", uri)
        }
    }
}
