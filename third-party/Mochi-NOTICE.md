# Mochi Compose 归属与适配说明

- 上游：https://github.com/feice11/mochi-compose
- 固定提交：`70636705c25b170d9424c9ea6669752ab8f6ece1`
- 许可：Apache License 2.0，完整许可见 [glass-Apache-2.0.txt](licenses/glass-Apache-2.0.txt)。
- Copyright 2026, mochi-compose contributors.

本项目参考 `LiquidRecipe.kt` 和 `LiquidShaders.kt`，修改为现有 Miuix KMP 的运行时着色器。对应文件为 `MochiRegular.kt`。

适配使用共享胶囊/圆形轮廓、Regular 浅深矩阵、内外折射与背面柔化；背景由 Miuix 采样，模糊使用加权多点采样，不包含上游 Android 专用背景金字塔和玻璃组渲染器。
