// 崩溃报告由独立进程呈现，确保原应用进程退出后仍可完整复制堆栈。
package com.ohmyfly.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = CrashReporter.read(this)
        val details = TextView(this).apply {
            text = report
            textSize = 12f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(20, 12, 20, 12)
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("OhMyFly 启动失败")
            .setMessage("应用遇到错误，复制下方完整日志发给开发者，便于定位问题。")
            .setView(ScrollView(this).apply { addView(details) })
            .setPositiveButton("复制完整日志") { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("OhMyFly 崩溃日志", report))
                Toast.makeText(this, "崩溃日志已复制", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("关闭") { _, _ -> finishAndRemoveTask() }
            .setCancelable(false)
            .show()
    }
}
