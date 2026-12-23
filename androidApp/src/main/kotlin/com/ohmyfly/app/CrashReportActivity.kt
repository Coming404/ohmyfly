// 崩溃日志在独立任务中保留；正文可滚动，底部操作始终可见。
package com.ohmyfly.app

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class CrashReportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = CrashReporter.read(this)
        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(12))
        }
        panel.addView(TextView(this).apply {
            text = "OhMyFly 启动失败"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
        }, LinearLayout.LayoutParams(-1, -2))
        val log = TextView(this).apply {
            text = report
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(4), dp(12), dp(4), dp(12))
        }
        panel.addView(ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            addView(log, ViewGroup.LayoutParams(-1, -2))
        }, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
        panel.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            addView(Button(context).apply {
                text = "复制日志"
                setOnClickListener {
                    getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("OhMyFly 崩溃日志", report))
                    Toast.makeText(context, "崩溃日志已复制", Toast.LENGTH_SHORT).show()
                }
            })
            addView(Button(context).apply {
                text = "关闭 App"
                setOnClickListener { finishAndRemoveTask() }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        dialog.setContentView(panel)
        dialog.setCancelable(false)
        dialog.show()
        val width = (resources.displayMetrics.widthPixels - dp(32)).coerceAtMost(dp(560))
        val height = (resources.displayMetrics.heightPixels - dp(80)).coerceAtMost(dp(720))
        dialog.window?.setLayout(width, height)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
