# 工程、视觉与验证方案

本文描述当前最小工程和后续实施方案。已创建结构不等于已通过云端编译。需求优先级：用户决定 → 项目规则 → 锁定版本的官方文档/源码。不得擅自替换 Miuix 或增加桌面端。

## 1. 两种“脚手架”分开理解

- **项目工程脚手架**：Gradle、模块、Android/iOS 入口、依赖与工作流。
- **Miuix Scaffold**：页面布局容器，提供顶栏、底栏、浮动按钮、弹层等插槽。它不是项目生成器，不决定业务架构。

首选工程底座为官方 Kotlin/KMP-App-Template。保留 shared、androidApp、iosApp、Wrapper、版本目录，裁剪 desktopApp、webApp 和展品演示业务。删除不必要的 Koin/Coil/Ktor 示例接入，但不为“精简”破坏平台启动代码。是否引入这些库由实际需求决定。

备选为官方 Kotlin Multiplatform Wizard，选择 Android+iOS 和共享 Compose UI。当前在手机/iSH 工作时，GitHub 模板更便于检查和移交 Actions。Miuix example 只作视觉/API参考，不整包复制：它包含更多平台、构建逻辑和不符合本项目的 iOS 示例部署设置。

## 2. 建议工程形态

```text
ohmyfly/
├── androidApp/                 Android Activity、Manifest、系统能力
├── iosApp/                     Swift 宿主、Xcode 工程、签名配置
├── shared/
│   └── src/
│       ├── commonMain/kotlin/
│       │   ├── app/            App、主题、导航
│       │   ├── feature/        塔台、航班、起飞、设置
│       │   ├── core/           业务模型、仓库接口、状态
│       │   └── designsystem/   页面令牌与少量业务组件
│       ├── commonMain/composeResources/
│       ├── commonTest/
│       ├── androidMain/       Go Android 桥接、文件与安全存储
│       └── iosMain/           Go Apple 桥接、文件与安全存储
├── native-core/                Go 封装与必要补丁，独立 go.mod
├── gradle/libs.versions.toml
├── gradle/wrapper/
├── .github/workflows/
└── docs/
```

早期一个 shared 模块加 Go 核心即可，不先拆大量空模块。最终目录服从所选模板及 AGP/KMP 插件要求，不能把示意树当作已通过的构建配置。

## 3. Miuix 页面布局

入口使用 MiuixTheme；页面骨架使用 `top.yukonga.miuix.kmp.basic.Scaffold`，不因名称相同误导入 Material Scaffold。

- 顶栏/底栏和主要控件优先使用 Miuix 对应实现。
- 内容正确应用 Scaffold 提供的 PaddingValues；不要在多个层级重复添加系统边距。
- Miuix OverlayDialog、OverlayListPopup 等需要位于其 Scaffold 弹层宿主范围内。
- 顶栏滚动时按文档接入 nestedScroll；键盘、底部手势区、刘海横竖屏分别验证。
- Scaffold 只解决页面结构，不决定字体、栅格、页面间距或数据流。
- 文档与 API以锁定的 0.9.4 标签为准，不能直接复制 main 分支新组件。
- 设置子页当前使用已固定的miuix-nav 0.9.4 NavDisplay与可保存NavBackStack；五个一级入口仍互斥切换，底栏外观与路由运行时分开。路由键复用SettingsPage枚举的稳定名字，启用同Kotlin版本的序列化插件与上游同版JSON1.11.0；不将草稿/凭据放入导航栈，也不改DataStore格式。旧三端SettingsBackHandler已删除，系统/预测返回共享库事件链，镜像编辑优先关闭/取消保留；决定和未实测边界见[设置路由](../.agents/notes/implemented/architecture/2026-10-20-settings-navdisplay.md)。
- 用户已要求引入 miuix-blur 0.9.4，Android 最低版本相应提升到 API33 / Android13；iOS 保持16.0。

## 4. 视觉规则

Miuix 已提供颜色、文字层级和组件 Defaults，项目只补页面级规则，不再造一整套平行主题。

**概览页按锁定版官方 example 惯例与组件 Defaults 实施；不是强制的整页模板：**

| 用途 | 当前概览采用 |
|---|---|
| 卡片外侧、卡片间隔 | 12dp，参考同tag example |
| 分组标题 | SmallTitle 默认28dp/8dp 内距、14sp Bold |
| 标准列表行 | BasicComponent 默认16dp内距、17sp Medium标题与14sp说明 |
| 卡片内部 | 标准行自己提供内距，避免给Card再次叠加 |
| 图标 | 业务线条图标24dp，不替换组件内部图标默认值 |
| 圆角 | Card 默认 24dp |

航班保留卡片列表与选择语义；运行时不包含固定假航班或假延迟，初始为空。禁止通过全局density/fontScale缩放掩盖布局问题。LiquidGlass基于系统动态强调色，使用 Miuix `TonalSpot` / `Spec2025` 色板；Expressive 使用官方 Expressive 调色板，支持自动与固定种子。浅色 Android/iOS 页面底色统一为 `#F0F1F3`，卡片使用纯白层次；暗色模式使用主题 surface/container 角色。默认液态玻璃使用 Melox 共用采样与折射链路，表面填充默认为0，深色选中态为中性灰。导航外壳与选中镜片采用 Kyant Shapes 连续曲率轮廓，半径集中于 `AppCorners.NavigationCornerFraction`，静态选中镜片扣除6dp内缩。外框高62dp，0.5短边半径使轮廓保持胶囊比例与连续曲率；选中镜片按相同边界扩张至按压尺寸。细边、裁剪、录制层共用路径，折射与高光直接读取控制点。Android 和 iOS 共用相同按压形变、折射、色散与聚光 shader。顶栏叠加6dp渐进模糊。抽屉、对话框、浮层与菜单保留普通组件表面。

- 一级页面与设置子页共享 `AppPageSpring`。分页切换从当前偏移继续，设置页沿用 Miuix NavDisplay 的滑退速度、进栈、返回与取消。到位后的横向拉伸最多 3%，减少动态时直接切页。底栏预览跟随镜片中心，松手提交，读屏只报告已打开页。镜片和共用按钮使用更快的 `AppControlSpring`，工具栏图标沿用原点击事件和 Miuix `SinkFeedback`。
- 悬浮导入抽屉与贴底抽屉共用 Miuix `DialogLayout` 宿主和 `AppSheetMotion`。打开、关闭、拖动松手和预测返回取消使用 `AppPageSpring`。退场按当前高度和底部间距换算位置，第一次离屏即结束。航班筛选的内容高度在窗口的 42% 和 72% 之间弹性切换。塔台与航班搜索框从顶部展开和收起，使用控件弹簧，退出结束后移除列表项。
- 文字优先引用 `MiuixTheme.textStyles`，仅为起飞大数字等明确用途增加样式。
- 默认使用平台适配字体；不擅自打包小米专有字体或把字体授权视为组件库授权的一部分。
- 系统字体放大、长名称、中英文混排、深色模式必须检查；信息不只靠颜色区分。
- 延迟、吞吐、状态使用稳定语义；单位与数值层级清晰，数值刷新不引起布局抖动。
- 不把所有 dp/sp 常量机械抽成命名常量。抽出重复或有产品语义的值即可。
- 不用注解伪造稳定性；只有满足契约时使用 @Immutable/@Stable。
- 共享视觉不等于共享所有系统行为；iOS 返回/文件选择/分享与权限走平台适配。

设计流程：先定义最少页面令牌 → 使用 Miuix 实现 → 对照真机截图检查对齐、层级与状态 → 按 Apple HIG 检查 iOS 系统交互。

## 5. Go 桥接

航班代理连接、吞吐与统计继续由Go负责；GitHub镜像的有界公开小资源HTTP探测是独立控制面操作，不搬运航班起飞负载，也不因此提前接入Go核心。设置使用DataStore Preferences存非敏感配置，平台路径与安全边界见[设置与镜像](settings.md)。

先验证 gomobile 窄接口生成 AAR / Apple framework 或 XCFramework，再由 Kotlin Android、Kotlin/Native 接入。若真实阻碍出现，才评估自定义 C ABI；未构建不能宣布某条路线一定可行或不可行。

建议最少接口：初始化沙盒目录、导入配置、启动任务、取消任务、接收事件、释放资源。内部复杂 map/代理对象不直接跨语言暴露。

事件契约包含 sessionId、nodeId、事件类型、数值单位与错误码；Kotlin 将回调转换为 Flow/StateFlow。时间值显式定义毫秒，避免 Go time.Duration 默认 JSON 纳秒语义。不要在回调中直接改 UI 或让主线程执行阻塞起飞。

不要把修正解析结果再送入旧 LoadProxies 后重复按 server:port 删除。Mihomo 版本只能维护一套，不同时打包两套核心。提取上游代码后保留来源、补丁、测试和许可证。

## 6. Actions 与本地边界

### 目录事实与导入峰值

SQLite 是塔台、完整节点、来源与已应用资格的事实源；共享层仅保留100条分页、每列表最多5批及共享50 MiB估算LRU。旧 `SubscriptionTowerStore` 已删除，名称、用量、过滤、取消与提交经统一 `CatalogRefreshService` 写入目录。

主订阅名称和流量先以 `clash.meta` 发 HEAD，失败或缺少所需元信息则发 GET，仍缺失再按设置内 UA 顺序执行 HEAD→GET；取得所需信息后立即停止查询。名称与整份用量各自保留第一个有效结果；已有自定义名称不覆盖，provider 元信息不参与。元信息阶段仅返回名称和用量，所有元信息 GET 正文均不进入节点候选。随后独立使用设置中的节点 UA 获取、比对和解析；`clash.meta` 为元信息专用，节点候选会排除它，候选为空时使用原有三个内置 UA，不迁移已保存设置。HEAD/GET 单次请求上限均读取「塔台与过滤」的 `timeoutSeconds`，默认15秒；查询与节点导入共用 `min(timeoutSeconds * 4, 60秒)` 总预算，剩余预算不足时实际等待会缩短，并为节点阶段保留请求时间。

真实导入将正文按32K UTF-16字符分块放入私有SQLite解析会话。Go解析结果按约900000字节缓冲，以单条集合SQL分批写入；共享层按字节批读并仅缓存当前解析页，超大单节点独立返回。名称/协议过滤继续使用既有Kotlin实现，回传解析会话、记录序号、过滤资格和来源覆写，由Go直接复制暂存；会话关闭前必须提交尾批引用。完整节点不再重复往返桥接，可信Go解析结果复用ContentHash，外部完整节点仍重新计算。

单个来源内的协议链接、YAML节点正规化和入库前节点解码/去重键计算使用有序工作池，工作数随 `runtime.GOMAXPROCS(0)`，不随节点总数增长。节点可并行计算，统计、来源序号与SQLite批次仍按输入顺序合并；取消或输出失败后等待所有工作协程结束。YAML文档解码保留原有整文档语义，锚点共享的可变选项在正规化前复制。塔台进度从首个来源排队到全部来源结束使用单调时钟，合并来源不重置计时；日志与卡片按毫秒、秒、分钟、小时自动换算并保留两位小数。

来源创建、解析引用及外部节点暂存按编码后JSON数组的900000字节预算自适应分批，计入UTF-8多字节、JSON转义、数组括号及元素逗号，不固定条数。原生桥接在解码前拒绝超过1 MiB的请求，超大外部节点继续独立分块。provider广度优先队列也落盘；每个UA独立推进请求、重试和已配置镜像回退，UA启动间隔为50–100毫秒。下载完成即可进入同一来源的候选处理，解析和会话释放串行归属，HTTP失败后的重试不等待解析锁；不同来源继续使用设置中的解析并发。相同正文复用原生会话，每个UA只持有当前最优候选；所有请求链结束后按配置顺序做完整择优，等质量结果不受网络返回顺序影响，非选中会话最后一次引用释放时关闭。UA覆盖比较只保留标量索引与当前字段记录，不常驻全部完整字段树。

目录使用WAL、一个写连接和最多两个query_only读取连接，保留synchronous=EXTRA。摘要、分页、详情、筛选输入、任务状态、指标摘要、历史结果和解析记录读取均使用只读连接，可与写入共存；每个读取事务结束即释放快照。同步原生桥接使用协程IO调度，不占用默认计算调度器；塔台与解析并发仍由现有业务设置控制。短交互写入登记期间，导入在新请求、解析批次落库、准备批次落库及最终事务开始前让行，等待不持有数据库连接，取消可中止等待；已开始的事务保持原子性，不抢占。完整节点解码与去重键准备在最终提交之前分批执行，最终事务重新核对generation与规则，使用集合SQL增量写正式节点及来源关联，仅更新变化字段、删除本轮消失或不合格的来源序号，不再先清空来源关系；其他来源仍引用的节点配置保持不变；多名称重分类、历史迁移与孤立节点回收限于本次涉及的内容哈希。只有最后事务提交成功才替换正式目录。

分组和节点编辑在写入确认后立即报告结果，目录与列表刷新独立完成；导入来源发布不等待页面分页。航班筛选仅在航班页打开时执行；其他页面使用只读分组摘要，不为显示分组触发全表筛选暂存写入。

`rawInput` 对链接保留解码层后的原链接，对 YAML 保留标准化前字段映射的重新编码表示；正式节点保留首个完整归一化配置，全部来源独立关联并保留原名与 rawInput，不保留整个原文档注释/空白/锚点布局。基础去重统一使用 `flight.ContentHash()`，删除旧 fingerprint/version 路径。

下载正文String、Go整份YAML解析树及单个大记录仍可能存在；SQLite拼接也可能复制。50 MiB仅是列表与结果摘要的估算缓存预算，不预分配，也不代表导入峰值内存上限。刷新提交保存 `committed_generation`，提交返回异常先回读status；页面重读失败使用待确认提示，前台恢复重新读取SQLite修订。


### 任务与结果

SQLite 另保存任务配置快照、节点 run、指标和平台完整历史；指标与目录使用独立修订，批量摘要包含每个平台身份、状态、地区与时间。任务/结果成功提交不等待显示刷新；摘要失败保留待重读状态，翻页或筛选变化后重新读取当前集合。schema、单位、状态、取消/重启、JSON API 与旧开发 v1 拒开条件统一见[目录任务与测量结果契约](catalog-results.md)。摘要当前仍按本批节点历史做窗口排序，历史增长成本尚未改为有界查询。

**用户已明确：完整构建交给 GitHub Actions。本地 JDK 17 保持现状，不作为工程版本限制或验收阻碍。**

- 本地：源码结构、差异、文档与配置检查；可运行的轻量单测按需执行。
- 不要求本地下载 Gradle distribution、Android SDK/NDK、Kotlin/Native 全量缓存。
- 仓库保留 Wrapper 和校验配置，Actions 使用 Wrapper，禁止依赖 runner 全局 Gradle版本。
- 快速 CI：格式/静态检查、共享业务与 Go 单测、依赖解析；按修改路径组织任务。
- Android Release：启用 R8 代码压缩与资源收缩；gomobile Android AAR 使用 Go linker `-s -w` 去除 native 调试符号。保留三 ABI 独立 APK 和完整 Mihomo 协议能力，CI 汇报每 ABI APK 与 `libgojni.so` 字节数。此前 ARM64 APK 98,099,182 字节；本轮优化结果等待新构建测量。
- iOS CI：macOS + 固定 Xcode/JDK → iphoneos/arm64/Release 归档并仅上传待用户重签的 IPA 原文件，归档/符号只保留为 CI 中间结果；不分发旧 Debug 模拟器产物。具体边界见 [真机 Release 构建](release-builds.md)。
- 工作流的 JDK、Go、Xcode、SDK、Gradle等必须固定或受控，不能因“本地忽略版本”而在云端任意使用 latest。
- 缓存按平台/工具链/依赖锁区分；产物设置短保留期。macOS完整打包可手动触发，避免每个文档改动都启动。
- PR 不向不可信代码暴露签名与发布 secrets；fork PR 只做不依赖秘密的检查。

## 7. 验证门槛

P0：双端 App + Miuix Scaffold 可构建；iOS16/API33约束可满足。

P1：Go 库双端链接成功；启动、事件、取消、连续多次任务无崩溃/泄漏。

P2：塔台格式样本、去重碰撞、单航班起飞、错误隔离与流量提示通过。

P3：深浅色、小屏/大字体/长名称/横竖屏真机截图验收。

P4：按选定分发方式完成签名、许可证及源码交付。编译成功不等于 iPhone 可以直接安装；iOS16支持不能只通过最新系统模拟器运行来证明。
