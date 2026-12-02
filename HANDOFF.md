# 交接文档：OhMyFly 图片反馈修复与 Android 主题

> 生成时间：2026-12-03 01:44 +08:00 | 项目：`/var/minis/workspace/ohmydrift-core` | 分支：`feat/native-core` | 产品提交：`bf75171`、交接文档提交：`eab687a` | 均未推送。

## 1. 会话目标 (Goals)

- 按用户要求在本地提交图片反馈修复，并更新交接文档，供新窗口继续。
- 收尾本地暂存修改：Android SplashScreen 启动不显示应用图标；统一 Android/iOS 浅色背景并保留白卡片层次；主题强调色用于开关和主按钮；修复状态标记、异常消息、塔台底部操作、Mochi全黑采样及页面回顶问题。
- 提交后仅核对本地状态，不推送、不触发云构建、不下载产物。

## 2. 当前状态

### 已完成

- 图片反馈修复和Android主题调整已本地产品提交 `bf75171`；交接和当前状态文档单独提交为 `eab687a`，随后元信息校准提交 `9414f7a`。均未推送。
- 浅色页面背景统一 `#F0F1F3`，浅色卡片纯白；暗色保留主题surface/container。LiquidGlass使用Miuix `TonalSpot`/`Spec2025`系统强调色；开关轨道/滑块显式使用primary/onPrimary。
- Android 12及以上启动页图标和图标底色设为透明，窗口底色为页面灰；Launcher桌面图标保持不变。
- 交接、权威状态页与工程视觉说明随后单独提交更新，改动均在本地，未推送。
- 前一轮本地改动一并纳入暂存：状态圆标14/18/48dp；目录异常文字13sp、18sp行高；塔台三操作等宽、48dp高；顶栏渐进模糊4→6dp；Android整条顶栏回顶；iOS `scrollsToTop` 唯一接收代理；Mochi背景图集首级低通应用正确Inset，避免透明边导致全黑。
- 最终提交前已复验：`python3 -m unittest discover -s tools/tests` 112项通过；`python3 tools/check_project.py`通过；18个变更Kotlin文件 tree-sitter 语法解析通过；SkSL三段编译及Skia离屏渲染通过；当前暂存差异检查通过。

### 进行中

- 本轮范围内没有待执行的提交或云端任务。
- 用户要求不推送、不启动新的云构建。

## 3. 关键决策 (Decisions)

- 提交前排除 `AGENTS.md`、`CLAUDE.md`、`.audit/` 与旧历史文件。用户另行要求更新交接/状态/视觉说明，故这3份文档在第二笔本地提交中单独更新。
- **本地提交不推送**：用户明确要求本地提交；不得将此授权扩展为push或GitHub Actions构建。
- **背景层次**：用户纠正“卡片应白色”，浅色页为`#F0F1F3`、卡片白色；请保持此明确要求。
- **双端浅色一致**：使用共享`AppSurfaceColors`常量，Android系统动态色不再改变浅色页面底色；品牌强调色仍从Android系统代表色输入Miuix TonalSpot。
- **保留iOS/Android行为**：iOS状态栏回顶通过独占候选UIScrollView触发；系统原有可回顶视图状态应恢复。Android在顶栏区域处理回顶；交互按钮仍优先处理自身点击。
- **玻璃实现**：Mochi是双端共用Compose shader自绘，不使用iOS原生Liquid Glass；Melox原材质与交互保留。图集预处理必须将原始Backdrop坐标和扩展纹理Inset对齐。

## 4. 改动文件 (Files)

产品提交 `bf75171`「修正跨端表面层次与Android启动主题」包含25个产品源码、资源和验证文件：

- `androidApp/src/main/AndroidManifest.xml`、`androidApp/src/main/res/values/{colors,styles}.xml`、`androidApp/src/main/res/values-v31/styles.xml`：启动主题隐藏系统Splash图标，统一初始底色，不动Launcher icon。
- `shared/src/commonMain/kotlin/com/ohmyfly/ui/AppSurfaceColors.kt`、`AppTheme.kt`：跨端灰色页面/白色卡片、主题TonalSpot动态强调色。
- `ui/TowerCard.kt`、`FlightCard.kt`、`TowerCardActions.kt`、`ChromeMetrics.kt`：卡片表面、塔台等宽操作区与触控尺寸。
- `ui/StatusIcon.kt`、`CatalogNotice.kt`、`CatalogText.kt`、`DriftTopBar.kt`：标记尺寸、固定错误消息字号、回顶触控范围。
- `ui/glass/GlassPreset.kt`、`MochiEnvironment.kt`、`MochiRegular.kt`、`MochiSampling.kt`：渐进模糊增强与Mochi背景采样修复。
- `ui/settings/SettingsControls.kt`：开关主色。
- `shared/src/iosMain/kotlin/com/ohmyfly/ui/ScrollToTop.ios.kt`：恢复冲突的scrollsToTop状态。
- `shared/src/commonTest/kotlin/com/ohmyfly/ui/AppSurfaceColorsTest.kt`、`AppThemeAnimationTest.kt`，以及`tools/tests/test_glass_pipeline.py`、`test_page_header.py`、`test_production_ui.py`：行为回归覆盖。

文档提交随后更新了 `docs/engineering.md`、`docs/context/NOW.md`、`HANDOFF.md`。

## 5. 未决问题 & 阻塞

- 本地产品提交已完成；handoff和NOW文档已提交，最新状态校准见提交 `9414f7a`。未推送。
- 完整Kotlin/Android/iOS编译没有运行；未做Android/iOS真机验收。特别是Android 12+启动过渡、iOS多个原生UIScrollView竞争回顶和真实Miuix裁剪下的非局部Mochi图集采样，需要实际构建/设备确认。
- 先前Release `46699626937`中Android job success、iOS job cancelled；其前一次iOS编译出现`ScrollToTop.ios.kt`的`NSObject`包导入错误，已由提交`7221c16`改为`platform.darwin.NSObject`。不能声称iOS构建成功。
- `AGENTS.md`、`CLAUDE.md`、`.audit/`与历史资料有本地未提交改动，未纳入提交。

## 6. 下一步 (Next Steps)

- 图片反馈修复与交接均已在本地提交完成，不推送。
- 后续若要确认真机体验，重新授权后运行双端构建并检查Android启动页、主题层次、回顶与Mochi材质。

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
