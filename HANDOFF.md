# 交接文档：OhMyFly 图片反馈修复与 Android 主题

> 生成时间：2026-12-03 00:50 +08:00 | 项目：`/var/minis/workspace/ohmydrift-core` | 分支：`feat/native-core` | 基线 HEAD：`7221c16fdd899b1dfd2ded3bf32298d389900595` | 交接时产品修改已暂存，尚未提交；不推送。

## 1. 会话目标 (Goals)

- 按用户要求在本地提交图片反馈修复，并更新交接文档，供新窗口继续。
- 收尾本地暂存修改：Android SplashScreen 启动不显示应用图标；统一 Android/iOS 浅色背景并保留白卡片层次；主题强调色用于开关和主按钮；修复状态标记、异常消息、塔台底部操作、Mochi全黑采样及页面回顶问题。
- 提交后仅核对本地状态，不推送、不触发云构建、不下载产物。

## 2. 当前状态

### 已完成

- 图片反馈涉及的产品代码与文档已暂存：25个产品源码/资源/测试文件，以及 `HANDOFF.md`、`docs/context/NOW.md`、`docs/engineering.md` 3个交接/现状/视觉规则文档。
- 浅色页面背景统一 `#F0F1F3`，浅色卡片纯白；暗色保留主题surface/container。LiquidGlass使用Miuix `TonalSpot`/`Spec2025`系统强调色；开关轨道/滑块显式使用primary/onPrimary。
- Android 12及以上启动页图标和图标底色设为透明，窗口底色为页面灰；Launcher桌面图标保持不变。
- 旧HANDOFF已原样归档：`handoff/history/handoff-20261203-0049-before-mochi-ui-fixes.md`，归档与原件 `cmp` 一致。项目状态权威文档 `docs/context/NOW.md` 已更新到本任务；`docs/engineering.md` 已将旧Neutral调色板/玻璃描述修正为当前实现。
- 前一轮本地改动一并纳入暂存：状态圆标14/18/48dp；目录异常文字13sp、18sp行高；塔台三操作等宽、48dp高；顶栏渐进模糊4→6dp；Android整条顶栏回顶；iOS `scrollsToTop` 唯一接收代理；Mochi背景图集首级低通应用正确Inset，避免透明边导致全黑。
- 最终提交前已复验：`python3 -m unittest discover -s tools/tests` 112项通过；`python3 tools/check_project.py`通过；18个变更Kotlin文件 tree-sitter 语法解析通过；SkSL三段编译及Skia离屏渲染通过；当前暂存差异检查通过。

### 进行中

- 28项产品与交接文档改动已暂存，等待最后核对并本地提交。
- 用户要求不推送、不启动新的云构建。

## 3. 关键决策 (Decisions)

- **只提交产品和必要验证文件**：提交Android启动资源、平台UI/主题/Mochi修复及对应公共测试；排除 `AGENTS.md`、`CLAUDE.md`、`HANDOFF.md`以外的用户规则文件、历史资料、`.audit/`和临时日志。当前要求会更新并提交 `HANDOFF.md`、`docs/context/NOW.md` 与 `docs/engineering.md`。
- **本地提交不推送**：用户明确要求本地提交；不得将此授权扩展为push或GitHub Actions构建。
- **背景层次**：用户纠正“卡片应白色”，浅色页为`#F0F1F3`、卡片白色；请保持此明确要求。
- **双端浅色一致**：使用共享`AppSurfaceColors`常量，Android系统动态色不再改变浅色页面底色；品牌强调色仍从Android系统代表色输入Miuix TonalSpot。
- **保留iOS/Android行为**：iOS状态栏回顶通过独占候选UIScrollView触发；系统原有可回顶视图状态应恢复。Android在顶栏区域处理回顶；交互按钮仍优先处理自身点击。
- **玻璃实现**：Mochi是双端共用Compose shader自绘，不使用iOS原生Liquid Glass；Melox原材质与交互保留。图集预处理必须将原始Backdrop坐标和扩展纹理Inset对齐。

## 4. 改动文件 (Files)

当前预计暂存25个产品文件，另有本次应纳入提交的3个文档：

- `androidApp/src/main/AndroidManifest.xml`、`androidApp/src/main/res/values/{colors,styles}.xml`、`androidApp/src/main/res/values-v31/styles.xml`：启动主题隐藏系统Splash图标，统一初始底色，不动Launcher icon。
- `shared/src/commonMain/kotlin/com/ohmyfly/ui/AppSurfaceColors.kt`、`AppTheme.kt`：跨端灰色页面/白色卡片、主题TonalSpot动态强调色。
- `ui/TowerCard.kt`、`FlightCard.kt`、`TowerCardActions.kt`、`ChromeMetrics.kt`：卡片表面、塔台等宽操作区与触控尺寸。
- `ui/StatusIcon.kt`、`CatalogNotice.kt`、`CatalogText.kt`、`DriftTopBar.kt`：标记尺寸、固定错误消息字号、回顶触控范围。
- `ui/glass/GlassPreset.kt`、`MochiEnvironment.kt`、`MochiRegular.kt`、`MochiSampling.kt`：渐进模糊增强与Mochi背景采样修复。
- `ui/settings/SettingsControls.kt`：开关主色。
- `shared/src/iosMain/kotlin/com/ohmyfly/ui/ScrollToTop.ios.kt`：恢复冲突的scrollsToTop状态。
- `shared/src/commonTest/kotlin/com/ohmyfly/ui/AppSurfaceColorsTest.kt`、`AppThemeAnimationTest.kt`，以及`tools/tests/test_glass_pipeline.py`、`test_page_header.py`、`test_production_ui.py`：行为回归覆盖。
- `docs/engineering.md`、`docs/context/NOW.md`、`HANDOFF.md`：更新当前视觉规则与跨会话状态。

提交前以 `git diff --cached --name-only` 的实际输出为准，确保暂存路径清单干净。

## 5. 未决问题 & 阻塞

- 完整Kotlin/Android/iOS编译没有运行；未做Android/iOS真机验收。特别是Android 12+启动过渡、iOS多个原生UIScrollView竞争回顶和真实Miuix裁剪下的非局部Mochi图集采样，需要实际构建/设备确认。
- 先前Release `46699626937`中Android job success，iOS job cancelled；其前一次iOS编译出现`ScrollToTop.ios.kt`的`NSObject`包导入错误，已由提交`7221c16`改为`platform.darwin.NSObject`。不能声称iOS构建成功。
- 最终暂存内容为25个产品文件及3个文档。项目规则与历史资料仍未暂存：`AGENTS.md`、`CLAUDE.md`、`.audit/`、`docs/context/history/now-20261107-011949-before-logging.txt`、`handoff/history/handoff-20261103-085158-before-native-core.md`、`handoff/history/handoff-20261107-011949-before-logging.md`、`handoff/history/handoff-20261118-142451-before-subscription-name.md`。均不纳入本次提交。

## 6. 下一步 (Next Steps)

- [x] 复核仅暂存本次产品修改和3份必要文档，`git diff --cached --check`通过；112项Python测试、`tools/check_project.py`及18个Kotlin文件tree-sitter语法解析均通过。
- [ ] 以中文提交信息本地提交，例如：`修正跨端表面层次与Android启动主题`；提交后确认HEAD和工作区状态。
- [ ] 保持不推送、不启动云构建。后续若用户需要双端编译，再按新授权操作。

## 7. 恢复指引 (How to Resume)

```sh
cd /var/minis/workspace/ohmydrift-core
git status --short --branch
git log -3 --oneline
git diff --cached --stat
git diff --cached --check
```

先看`PROJECT_INDEX.md`，再看本文件、`docs/context/NOW.md`、相关项目规则和当前staged diff。仓库此前发生过iOS `NSObject`导入构建失败，最新修复已推送至`7221c16`。不要把工作树中原有规则/历史文档改动一并提交。

## 8. 环境 / 约束

- Minis/iOS；本地iSH Alpine Linux。仓库路径`/var/minis/workspace/ohmydrift-core`，分支`feat/native-core`，远端`Coming404/ohmyfly`。
- 固定版本：Miuix 0.9.4、Kotlin 2.4.20、Compose Multiplatform 1.12.0；Android最低API 33，iOS 16。
- 按项目约束不在本地执行Gradle/Kotlin/Xcode构建。构建使用GitHub Actions，但本次用户明确不推送。
- Git提交消息用中文；不加Co-Authored-By或AI署名。只有本地暂存的本次产品修改及明确更新的交接/状态/视觉说明可入提交。
