// 主进程 Activity 创建前注册处理器；崩溃报告页在独立进程运行。
package com.ohmyfly.app

import android.app.Application

class OhMyFlyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Application.getProcessName() == packageName) CrashReporter.install(this)
    }
}
