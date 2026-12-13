# 统一连续曲率

`ui-shapes` 是应用与 Miuix 0.9.4 共用的圆角层。非胶囊表面委托 Kyant Shapes 1.2.1 的 `RoundedRectangle(Continuous)` / `UnevenRoundedRectangle(Continuous)`，曲线采用 G2 连续曲率。正圆按钮和胶囊标签保留真圆／真胶囊；导航外壳与选中镜片直接使用同一库的连续曲率轮廓。

## 唯一配置入口

[`AppCorners.kt`](src/commonMain/kotlin/com/ohmyfly/shapes/AppCorners.kt) 管理应用半径和形状：

| 角色 | 基准半径 |
| --- | --- |
| 主卡片 | 24 dp |
| 设置卡片、普通按钮、输入框、通知 | 16 dp |
| 弹窗、抽屉 | 28 dp |
| 选择操作 | 18 dp |
| 内容块 | 12 dp |
| 紧凑控件 | 8 dp |
| 骨架文字 | 4 dp |

`shape(radius)` 返回共享的连续曲率轮廓；半径达到半短边时使用真胶囊。`tile(size)` 按图标底座尺寸计算半径。嵌套表面用 `inset(outer, spacing)` 计算内层半径，避免在调用处另写一套数值。

背景、裁剪、选择覆盖和描边必须使用同一半径。44 dp 点击范围、字号和布局间距继续由原控件负责，圆角层不改变点击行为。

## Miuix 接入

根构建将 `top.yukonga.miuix.kmp:miuix-squircle` 统一替换为本地 `:miuix-squircle` 项目，目录映射到 `ui-shapes`。保留原模块 group、项目名、公开函数签名与 JVM 文件名，覆盖组件内部的填充、裁剪、路径描边和按压反馈，避免在外侧再叠一层不同曲线。

固定版本的 `extension` 参数仍保留在接口中，实际曲率由 G2 几何决定；它不再拉伸名义半径。方向式四角随 RTL 翻转，绝对位置式四角保持物理方向。显式关闭库圆角开关时遵循原接口的圆弧分支。

## 玻璃表面

顶部标题和独立动作由 `NavigationBarShape` 保留真圆／真胶囊。导航外壳与选中镜片由 `ContinuousNavigationShape` 直接调用 Kyant 连续曲率轮廓；`AppCorners.NavigationCornerFraction` 统一控制半径，导航外框高62dp、比例0.5，外半径31dp；选中镜片静态内缩6dp，高约50dp、半径25dp。按压态外溢4dp，镜片高约70dp、半径35dp。裁剪、阴影、细边共用路径；折射和高光读取该路径右上角的三段三次曲线控制点，避免光学边界仍按旧半圆计算。Android 与 iOS 使用同一按压交互，轮廓按实际尺寸重新生成。

## 版本与维护

- `io.github.kyant0:shapes:1.2.1` 已由 Backdrop 2.0.1 间接使用，此处显式声明供形状层编译。
- Android、iosArm64、iosSimulatorArm64 跟随主项目目标与最低版本；设备单端归档遵循 `iosDeviceOnly`。
- 升级 Miuix 时核对其 squircle 公开签名及平台元数据；升级 Shapes 时核对连续曲率轮廓及胶囊饱和行为。
- Apple 提供 `.continuous` 与同心圆角公开能力；本实现复用跨平台 G2 曲线，匹配其设计风格，不声称使用 Apple 私有控制点。

## 鸣谢

- [Kyant Shapes 1.2.1](https://github.com/Kyant0/Shapes/tree/1.2.1)：连续曲率几何，[Apache-2.0](https://github.com/Kyant0/Shapes/blob/1.2.1/LICENSE)。
- [Miuix 0.9.4](https://github.com/compose-miuix-ui/miuix/tree/39c40f99844227b853f0049a0933b1f3ae6c00ba)：组件公开接口与描边内缩约定，Copyright 2026, compose-miuix-ui contributors，Apache-2.0；许可文本见[保留文件](../third-party/licenses/glass-Apache-2.0.txt)。
- [Apple RoundedCornerStyle.continuous](https://developer.apple.com/documentation/swiftui/roundedcornerstyle/continuous)、[ConcentricRectangle](https://developer.apple.com/documentation/swiftui/concentricrectangle)：连续曲率及同心布局设计依据。
