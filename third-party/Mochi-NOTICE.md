# Mochi Compose 归属与适配说明

- 上游：https://github.com/feice11/mochi-compose
- 固定提交：`70636705c25b170d9424c9ea6669752ab8f6ece1`
- 许可：Apache License 2.0，完整许可见 [glass-Apache-2.0.txt](licenses/glass-Apache-2.0.txt)。
- Copyright 2026, mochi-compose contributors.

本项目参考 `LiquidRecipe.kt` 和 `LiquidShaders.kt`，使用现有 Miuix KMP 背景采集和运行时着色器，Android 与 iOS 共用以下实现：

- `MochiRegular.kt`：Regular 浅深面色、内外折射与背面柔化；按压进度同步驱动厚度。
- `MochiLighting.kt`：Regular 窄峰、漫反射高光和椭圆混合法线；触点照明在材质内单次合成。
- `MochiSampling.kt`：复用上游 LOD 插值与图集思路，用共用效果链逐级生成二乘二低通层并保留原始背景，替代孤立九点采样。
- `MochiEnvironment.kt`、`GlassContrast.kt`、`GlassContrast.ios.kt`、`GlassContrast.android.kt`：根据同一低通背景统计表面明暗、前景对比和阴影；接入两端公开提高对比度设置。
- `MochiGroup.kt`、`MochiGroupMotion.kt`：对同一顶栏中的现有控件共享距离场及形变，仅维护本顶栏的实际布局，不引入全局玻璃控件注册系统。
- `MochiSurface.kt`、`MochiBackdrop.kt`、`MochiForeground.kt`：以共用 Compose 宿主分离背景和原控件绘制，保留原控件语义与点击。
- `MochiMaterialEffect.kt`、`MochiMaterialEffect.ios.kt`、`MochiMaterialEffect.android.kt`：应用侧平台适配接口；iOS 将完整图集绑定为独立 PictureShader 输入，避免最终表面的滤镜输入边界截断跨区域采样，Android 保留现有 RenderEffect 绑定。
- `MochiLens.kt`、`MochiNavigationSurface.kt`、`MochiBottomBar.kt`、`ChromeSurface.kt`、`ChromeGroup.kt`：将折射、按压和连续转场接入共用光学与导航宿主。

导航外壳由共享背景录制，Mochi 的选中镜片复用该材质与独立字形层。Melox 继续保留原始背景、4dp 录制层模糊、独立镜片高光和原按压配方。Mochi 双端共用镜片内部尺寸；应用安全区仍由各平台处理。

## 塔台导入抽屉

`TowerImportSheet.kt` 与 `TowerImportSheetMotion.kt` 参考上述固定提交的 `MochiSheet.kt`、`MochiSheetState.kt`：悬浮轮廓、按释放速度预测停靠点以及保留速度的弹簧收束。针对现有原型改为内容高度和可见区域 80% 两档；复用 Miuix `DialogLayout`，使用 Compose 共用的安全区、IME 与嵌套滚动。导入按钮为主题强调色实体胶囊，只有布局采用悬浮方式，不复用导航玻璃材质。
