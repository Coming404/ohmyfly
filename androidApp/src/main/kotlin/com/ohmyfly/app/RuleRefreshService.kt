// 按用户选择的最短周期向系统登记一次网络任务，配置关闭时立即撤销。
package com.ohmyfly.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.ohmyfly.catalog.initializeCatalog
import com.ohmyfly.templates.TemplateBackground
import com.ohmyfly.templates.TemplateScheduler
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

internal class AndroidRuleScheduler(context: Context) : TemplateScheduler {
    private val service = ComponentName(context, RuleRefreshService::class.java)
    private val jobs = requireNotNull(context.getSystemService(JobScheduler::class.java))
    private val jobId = 0x46454544

    // 同周期不重复登记，避免每次打开应用都重置系统退避计时器。
    override fun configure(hours: Int) {
        if (hours == 0) { jobs.cancel(jobId); return }
        val period = TimeUnit.HOURS.toMillis(hours.toLong())
        if (jobs.getPendingJob(jobId)?.intervalMillis == period) return
        val info = JobInfo.Builder(jobId, service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true).setPeriodic(period).build()
        jobs.schedule(info)
    }
}

// 进程被系统重新创建时不必启动 Activity。所有网络与目录操作离开主线程。
public class RuleRefreshService : JobService() {
    private var current: JobParameters? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onStartJob(params: JobParameters): Boolean {
        initializeCatalog(applicationContext)
        current = params
        thread(name = "template-refresh") {
            val success = TemplateBackground.perform()
            main.post {
                if (current === params) {
                    current = null
                    jobFinished(params, !success)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        if (current === params) {
            current = null
            TemplateBackground.cancel()
        }
        return true
    }
}
