# NOW

当前状态唯一来源。更新：2026-12-03 00:50 +08:00；基线 `7221c16`。图片反馈修复、Android主题调整和本次交接已暂存，准备只做本地提交。

## 当前任务：提交图片反馈修复并交接

- 项目 `/var/minis/workspace/ohmydrift-core`，分支 `feat/native-core`，远端 `Coming404/ohmyfly`。之前 `8fe7b1b` Mochi实现与 `7221c16` iOS NSObject导入修复已推送。
- 当前暂存28项：25项产品源码、资源、测试，加 `HANDOFF.md`、`docs/context/NOW.md`、`docs/engineering.md`。规则文件和历史资料仍排除。
- 浅色Android/iOS页面背景统一`#F0F1F3`，浅卡片为白色；LiquidGlass使用Miuix TonalSpot系统强调色，开关轨道与滑块显式使用primary/onPrimary。Android 12+ SplashScreen图标透明，Launcher icon保留。
- 图片修复还包含状态圆标14/18/48dp、固定多行异常提示字号、塔台底部三按钮等宽/48dp热区、顶栏模糊4→6dp、Android顶栏回顶、iOS scrollsToTop候选冲突处理和Mochi图集Inset采样修复。
- 最终复验：112项Python测试通过；`tools/check_project.py`与资源/差异检查通过；18个变更Kotlin文件tree-sitter语法解析通过；此前3个SkSL着色器编译及Skia离屏场景通过。
- Release `46699626937` Android success、iOS job cancelled；此前的iOS NSObject导入错误在已推送 `7221c16` 修正。Project checks `46699619992` success。完整iOS构建和真机表现仍未确认。

## 下一步

1. 复查staged范围与`git diff --cached --check`。
2. 用中文提交信息本地提交这些28项改动。
3. 核对HEAD和剩余工作区；不推送、不启动构建。

---

## 历史快照：2026-11-21 05:03

当前状态唯一来源。更新：2026-11-21 05:03 +08:00；以下基于当前 Git 工作树和本地验证结果。

## 当前任务与进展（2026-11-21）

- 开发工作树 `ohmydrift-core`，分支 `feat/native-core`，HEAD `5062358`「统一跨端界面的连续曲率」，本地领先远端2个提交，未推送。工作树包含用户规则／交接文档改动及本轮未提交产品修改。
- 页面转场已局部放慢约1.35倍：主导航保留 Miuix `springAnimateToPage`，设置子页弹簧刚度400降至约219.5；底栏按压／拖动回弹未改。
- 日志策略固定详情级；旧信息级设置读入与写回归一至详情。日志阅读级菜单移除，刷新和复制按钮对齐，日志页间距统一。
- 航班详情新增 ContentHash，配置区只呈现原始 `fields` 并保留字段顺序；详情字段与图标对齐，分隔线使用紧凑0.5dp细线。主导航航班图标使用 Miuix Send。
- Mihomo：新增 Mieru、OpenVPN 应用内部编辑链接解析；Tailscale YAML 节点不再要求普通 server/port 端点，认证、状态目录、出口节点等字段可保存与导出。YAML导出从节点配置中展平 `fields` 并恢复节点名称，保持Mihomo `proxies` 结构。
- 验证：NativeCore `go test ./...` 全模块通过；导出数据库集成回归通过；本地98项Python检查、项目结构检查及限定 `git diff --check` 通过。
- 未运行本地Gradle/Kotlin或Xcode构建、设备预览、Mihomo运行时 `adapter.ParseProxy` 校验或完整Tailscale运行测试。当前Tailscale范围是YAML导入／保存／导出，不含起飞测速。

## 后续可验证事项

1. 双端编译或云构建并真机查看导航、日志和航班详情布局。
2. Mihomo运行时适配尚未接入；当前Go YAML序列化检查不等于Mihomo节点运行校验。
3. 本轮所有修改未提交或推送；用户AGENTS／CLAUDE／HANDOFF等既有工作区改动保持原样。

---

## 历史记录：2026-11-07（原文保留，不代表当前状态）

以下日志阶段记录已经被上方当前状态替代，不据此重开旧任务或宣称当前双端编译通过。

核验：2026-11-07 01:19:49 +08:00；代码HEAD `14fd5fa`，项目 `/var/minis/workspace/ohmydrift-core`。本页与根交接本次更新后未提交；此前状态已[原样归档](history/now-20261107-011949-before-logging.txt)。

## 当前目标

日志重做已提交、推送并通过双端构建。当前等待最新日志版真机反馈；之后由用户选择塔台/航班界面等下一项工作。最近用户已结束“3×编译加速工具”话题，本次只要求生成交接，不继续CI改造。

## 进展

| 项目 | 当前状态 |
| --- | --- |
| 分支 | `feat/native-core`，HEAD `14fd5fa`，与本地 `origin/feat/native-core` 同步；尚未合并main |
| 解析 | 七批协议链接审查已推送；`a322541`补齐YAML规范化、数字凭据原文及provider导入；YAML专用后处理保持链接路径语义 |
| 订阅 | Kotlin/Ktor下载，Go解析并返回JSON；HTTP/inline provider最多3层、32个不同URL，共享导入预算，过滤后去重；塔台数据仍在内存 |
| 日志 | `cfc7aac`加入kotlin-logging8.0.5、Okio后台文件存储、日志页面和业务记录；`14fd5fa`修复iOS缺少okio.use导入 |
| 双端验收 | [Release 42251895016](https://github.com/Coming404/ohmyfly/actions/runs/42251895016) Android/iOS success；[Project checks 42251882522](https://github.com/Coming404/ohmyfly/actions/runs/42251882522) success |
| 测试 | 317项Kotlin测试全过，无失败/跳过（306 common、11 host）；本次新增20项。Python92项、项目检查、diff检查通过 |
| Go验收 | 上一阶段154个测试函数全模块test/vet通过；YAML464项差分452一致、12项已解释，VMess116/VLESS262全部一致 |
| 产物 | APK artifact13520672558；无签名IPA artifact13523150086，安装需用户重签。a322541独立原生库run42201654829已生成AAR/XCFramework |
| 真机 | 用户反馈无明显问题的是日志开发前iOS包；最新日志版未收到真机验收结论 |
| 工作区 | 功能代码已提交。用户AGENTS.md、CLAUDE.md改动未提交；根HANDOFF、此页及归档为本地文档改动 |
| 后台任务 | 无。旧日志执行代理153E2AB9已取消，主代理接管重做并交付，不恢复旧任务 |

## 已确认实现约束

- 业务直接 `logger.info/debug`，不恢复OperationTrace、自定义info/detail或payload包装。时间与格式、非阻塞入队、文件IO统一处理；不引入Kermit/Napier/MVIKotlin。
- 只有“信息”“详细”，详细包含信息。失败归信息并写清原因；详细覆盖过程、安全参数、分支依据、数量和耗时，不随重绘刷日志。
- 设置→日志提供记录/查看级别、单文件大小/总容量/保留天数、自定义持久化、刷新、详情复制、分页和清理确认。默认8 MiB/128 MiB/7天，大小及天数为正整数，总容量≥单文件。
- 日志存双端不备份沙箱，后台有界批量写JSONL；每页扫描≤256 KiB、返回≤200条，正文只保留当前页。清理与写入串行，旧查询游标失效可刷新。
- 覆盖应用生命周期/导航、设置读写回滚、镜像管理/探测/重定向/回退、塔台导入/provider/解析统计/过滤去重/同步删除。不记凭据、完整URL、响应正文、请求头值、节点指纹和原始异常消息。
- 网络与解析保持既有规则：UA设置优先；全部候选/重试/provider共用min(timeout×4,60s)；本机节点先过滤。协议有意偏差见 `native-core/README.md`，provider的旧“未编译”说明已被上述成功Actions结果替代。

## 阻塞与待定

- 日志代码和编译无当前阻塞；仍需真机检查配置重启、两档筛选、连续写入时翻页/清理和滚动体验。
- Android actual仍抛“Android 尚未接入 native-core”；APK成功只说明可编译，订阅解析桥接尚未接通。
- 塔台/航班完整UI、塔台持久化、Go起飞业务未完成。Cloudflare WebView尚未实现，Cookie策略需先定。赞助内容、U4等旧待办不因本次交接自动启动。
- 更早的iOS字距与首次着色器卡顿已选择接受现状；旧状态表中的“待改法”不再有效。
- iOS本次共20分22秒，Gradle16分25秒；Gradle/Go缓存命中。konan键使用整个版本目录哈希导致新增日志依赖后未命中，成功结束已保存缓存。没有接入额外3×工具，用户已结束该话题。
- `native-core/HANDOFF.md`及旧任务图未同步最新进展，按源码、本页和Actions判断；不照旧记录重开数字凭据或XHTTP拆分任务。

## 下一步

1. 收集最新日志版真机反馈，按具体问题修复。
2. 用户选择后再推进塔台/航班完整界面、Android AAR接入或持久化；本页不构成开工授权。
3. 新提交/推送/PR/Actions和每次子代理委派按用户最新授权执行。本次交接不自动提交。

## 证据入口

- [会话交接](../../HANDOFF.md)：关键决定、文件定位、恢复步骤及本地日志/差分路径。
- [选型记录](../research.md)：kotlin-logging8.0.5的Klibs/官方源码/Maven核实及实现职责。
- [运行手册](RUNBOOK.md)、[风险记录](RISKS.md)、[构建产物说明](../release-builds.md)。
