package com.ohmyfly.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Merge
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Send
import top.yukonga.miuix.kmp.icon.extended.Stopwatch

/** Shared Miuix icons from the complete library; only the BrandMark is original. */
internal object DriftIcons {
    val Overview = MiuixIcons.Home
    val Nodes = MiuixIcons.Layers
    val Flights = MiuixIcons.Send
    val Subscriptions = MiuixIcons.Link
    val ContentHash = MiuixIcons.Merge
    val Settings = MiuixIcons.Settings
    val Speed = MiuixIcons.Stopwatch
    val Clear = MiuixIcons.Basic.Close
    val Check = MiuixIcons.Basic.Check

    // 内外轮廓反向绕行，灯泡中心透出圆底颜色。
    val Lightbulb = ImageVector.Builder("Lightbulb", 24.dp, 24.dp, 24f, 24f)
        .path(fill = SolidColor(Color.White)) {
            moveTo(9f, 21f)
            curveTo(9f, 21.55f, 9.45f, 22f, 10f, 22f)
            lineTo(14f, 22f)
            curveTo(14.55f, 22f, 15f, 21.55f, 15f, 21f)
            lineTo(15f, 20f)
            lineTo(9f, 20f)
            close()
            moveTo(12f, 2f)
            curveTo(8.14f, 2f, 5f, 5.14f, 5f, 9f)
            curveTo(5f, 11.38f, 6.19f, 13.47f, 8f, 14.74f)
            lineTo(8f, 17f)
            curveTo(8f, 17.55f, 8.45f, 18f, 9f, 18f)
            lineTo(15f, 18f)
            curveTo(15.55f, 18f, 16f, 17.55f, 16f, 17f)
            lineTo(16f, 14.74f)
            curveTo(17.81f, 13.47f, 19f, 11.38f, 19f, 9f)
            curveTo(19f, 5.14f, 15.86f, 2f, 12f, 2f)
            close()
            moveTo(14.85f, 13.1f)
            lineTo(14f, 13.7f)
            lineTo(14f, 16f)
            lineTo(10f, 16f)
            lineTo(10f, 13.7f)
            lineTo(9.15f, 13.1f)
            curveTo(7.8f, 12.16f, 7f, 10.63f, 7f, 9f)
            curveTo(7f, 6.24f, 9.24f, 4f, 12f, 4f)
            curveTo(14.76f, 4f, 17f, 6.24f, 17f, 9f)
            curveTo(17f, 10.63f, 16.2f, 12.16f, 14.85f, 13.1f)
            close()
        }.build()

    // Mihomo 官方形象的猫形剪影，用独立图标区分核心加载状态。
    val Mihomo: ImageVector = ImageVector.Builder("Mihomo", 24.dp, 24.dp, 24f, 24f)
        .path(fill = SolidColor(Color(0xFF204778))) {
            moveTo(5.7f, 21.5f)
            curveTo(3.2f, 21.5f, 1.2f, 19.6f, 1.4f, 17.1f)
            curveTo(1.6f, 15.2f, 3.1f, 13.7f, 4.8f, 12.8f)
            curveTo(5.5f, 12.5f, 6.2f, 12.7f, 6.5f, 13.3f)
            curveTo(6.7f, 13.9f, 6.4f, 14.5f, 5.8f, 14.8f)
            curveTo(4.6f, 15.5f, 3.7f, 16.4f, 3.7f, 17.3f)
            curveTo(3.7f, 18.1f, 4.4f, 18.6f, 5.5f, 18.7f)
            curveTo(5.8f, 13.3f, 6.7f, 7.2f, 7.8f, 2.5f)
            curveTo(8.1f, 1.2f, 8.7f, 1.4f, 10.2f, 3.2f)
            lineTo(11.2f, 4.4f)
            curveTo(12.4f, 4.1f, 13.7f, 4.1f, 14.9f, 4.4f)
            lineTo(15.9f, 3.2f)
            curveTo(17.4f, 1.4f, 18f, 1.2f, 18.3f, 2.5f)
            curveTo(19.4f, 7.2f, 20.3f, 13.3f, 20.6f, 18.7f)
            curveTo(20.8f, 20f, 20.4f, 21.2f, 19.3f, 21.5f)
            curveTo(16f, 22.2f, 9f, 22.2f, 5.7f, 21.5f)
            close()
        }
        .path(fill = SolidColor(Color.White)) {
            moveTo(9.1f, 9.5f)
            curveTo(9.1f, 8.7f, 9.7f, 8.1f, 10.4f, 8.1f)
            curveTo(11.2f, 8.1f, 11.8f, 8.7f, 11.8f, 9.5f)
            curveTo(11.8f, 10.3f, 11.2f, 10.9f, 10.4f, 10.9f)
            curveTo(9.7f, 10.9f, 9.1f, 10.3f, 9.1f, 9.5f)
            close()
        }
        .path(fill = SolidColor(Color.White)) {
            moveTo(13.2f, 9.5f)
            curveTo(13.2f, 8.7f, 13.8f, 8.1f, 14.6f, 8.1f)
            curveTo(15.3f, 8.1f, 15.9f, 8.7f, 15.9f, 9.5f)
            curveTo(15.9f, 10.3f, 15.3f, 10.9f, 14.6f, 10.9f)
            curveTo(13.8f, 10.9f, 13.2f, 10.3f, 13.2f, 9.5f)
            close()
        }
        .path(fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 0.65f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
            moveTo(11.1f, 12.2f)
            curveTo(11.6f, 13f, 12.3f, 13f, 12.7f, 12.2f)
            curveTo(13.1f, 13f, 13.8f, 13f, 14.3f, 12.2f)
        }
        .build()

    /** Hexagonal cube from the app icon: thin outer hull, bold inner ring. */
    val BrandMark: ImageVector = ImageVector.Builder("BrandMark", 24.dp, 24.dp, 24f, 24f)
        .stroke(1.15f) {
            hexagon(10f)
            moveTo(3.34f, 7f); lineTo(7.67f, 9.5f)
            moveTo(20.66f, 7f); lineTo(16.33f, 9.5f)
            moveTo(12f, 17f); lineTo(12f, 22f)
        }
        .stroke(2.4f) { hexagon(5f) }
        .build()

    /** Pointy-top hexagon centred in the 24 grid; [r] is the centre-to-vertex radius. */
    private fun PathBuilder.hexagon(r: Float) {
        val dx = r * 0.866f
        moveTo(12f, 12f - r)
        lineTo(12f + dx, 12f - r / 2)
        lineTo(12f + dx, 12f + r / 2)
        lineTo(12f, 12f + r)
        lineTo(12f - dx, 12f + r / 2)
        lineTo(12f - dx, 12f - r / 2)
        close()
    }

    private fun ImageVector.Builder.stroke(width: Float, draw: PathBuilder.() -> Unit) = path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = draw,
    )
}
