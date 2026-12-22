// 后台只刷新已选周期且到期的规则，前台和系统回调共用同一目录。
import SwiftUI
import Shared
import BackgroundTasks

private final class RuleScheduler: NSObject, TemplateScheduler {
    static let shared = RuleScheduler()
    private let key = "rules.refreshHours"
    private let identifier = Bundle.main.bundleIdentifier! + ".rules"

    // 必须在启动完成前注册，不在视图重建时重复调用。
    func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: identifier, using: .main) { [self] task in
            let hours = UserDefaults.standard.integer(forKey: key)
            guard hours > 0 else { task.setTaskCompleted(success: true); return }
            submit(hours)
            task.expirationHandler = { TemplateBackground.shared.cancel() }
            DispatchQueue.global(qos: .utility).async {
                let completed = TemplateBackground.shared.perform()
                task.setTaskCompleted(success: completed)
            }
        }
    }

    // 前台只在策略变化或原任务缺失时登记，避免反复推迟最早执行时间。
    func configure(hours: Int32) {
        let old = UserDefaults.standard.integer(forKey: key)
        UserDefaults.standard.set(Int(hours), forKey: key)
        if hours == 0 {
            BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: identifier)
        } else if old != Int(hours) {
            submit(Int(hours))
        } else {
            BGTaskScheduler.shared.getPendingTaskRequests { [self] requests in
                guard !requests.contains(where: { $0.identifier == identifier }),
                      UserDefaults.standard.integer(forKey: key) == Int(hours) else { return }
                submit(Int(hours))
            }
        }
    }

    // 系统最终决定唤醒时间；不支持后台刷新的设备仍有前台到期补更。
    private func submit(_ hours: Int) {
        let request = BGAppRefreshTaskRequest(identifier: identifier)
        request.earliestBeginDate = Date(timeIntervalSinceNow: Double(hours) * 3600)
        do { try BGTaskScheduler.shared.submit(request) }
        catch { NSLog("无法登记规则刷新任务：%@", error.localizedDescription) }
    }
}

@main
struct iOSApp: App {
    init() {
        RuleScheduler.shared.register()
        TemplateBackground.shared.scheduler = RuleScheduler.shared
    }
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
