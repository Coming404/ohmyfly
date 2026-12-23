// 主进程写入完整异常报告，独立进程负责展示，避免原进程退出时丢失诊断入口。
package com.ohmyfly.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess

internal object CrashReporter {
    private const val FILE_NAME = "last-crash.txt"

    /** 安装全局异常处理并保留 Android 默认的进程终止行为。 */
    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                File(app.filesDir, FILE_NAME).writeText(report(app, thread, error))
                app.startActivity(Intent(app, CrashReportActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                })
            }
            previous?.uncaughtException(thread, error)
                ?: run { Process.killProcess(Process.myPid()); exitProcess(10) }
        }
    }

    /** 读取当前应用私有目录中的最近一次崩溃记录。 */
    fun read(context: Context): String = runCatching {
        File(context.filesDir, FILE_NAME).readText()
    }.getOrElse { "无法读取崩溃日志：${it.message ?: it::class.java.simpleName}" }

    private fun report(app: Application, thread: Thread, error: Throwable): String = buildString {
        appendLine("OhMyFly Android 崩溃日志")
        appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("进程: ${app.packageName}，线程: ${thread.name}")
        appendLine()
        val trace = StringWriter()
        error.printStackTrace(PrintWriter(trace))
        append(trace)
    }
}
