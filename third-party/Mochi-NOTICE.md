# Mochi Compose 归属与适配说明

- 上游：https://github.com/feice11/mochi-compose
- 固定提交：`70636705c25b170d9424c9ea6669752ab8f6ece1`
- 许可：Apache License 2.0，完整许可见 [glass-Apache-2.0.txt](licenses/glass-Apache-2.0.txt)。
- Copyright 2026, mochi-compose contributors.

## 塔台导入抽屉

`TowerImportSheet.kt`、`AppSheetHost.kt` 与 `AppSheetMotion.kt` 参考上述固定提交的 `MochiSheet.kt`、`MochiSheetState.kt`：悬浮轮廓、按释放速度预测停靠点以及保留速度的弹簧收束。针对当前界面改为内容高度和顶部工具栏下方两档；复用 Miuix `DialogLayout`，使用 Compose 共用的安全区、IME 与嵌套滚动。导入按钮为主题强调色实体胶囊，只有布局采用悬浮方式，不复用导航玻璃材质。
