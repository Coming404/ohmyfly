package com.ohmyfly.ui.settings

import com.ohmyfly.shapes.AppCorners
import com.ohmyfly.ui.appIconTint

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsLeadingIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp),
        tint = appIconTint())
}

@Composable
internal fun SettingsName(text: String) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface)
}

@Composable
internal fun SettingsSectionTitle(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    topPadding: Dp = 8.dp,
) {
    Row(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = topPadding)
        .semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = appIconTint())
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun SettingsPageIntro(title: String, hint: String = "") {
    // Large title aligned with SettingsSectionTitle text; the top bar on sub pages carries no title.
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold,
            color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
        if (hint.isNotBlank()) {
            Text(hint, fontSize = 13.sp, lineHeight = 18.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
internal fun SettingsHint(text: String, isError: Boolean = false) {
    if (!isError) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Normal,
            color = MiuixTheme.colorScheme.onSurfaceVariantActions, modifier = Modifier.fillMaxWidth())
        return
    }
    val color = MiuixTheme.colorScheme.error
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
    }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        com.ohmyfly.ui.StatusIcon(MirrorIcons.Alert, com.ohmyfly.ui.StatusSemantic.Error)
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Normal, color = color, modifier = Modifier.weight(1f))
    }
}

/** A read-only row has no click action, role or trailing navigation arrow. */
@Composable
internal fun SettingsInfo(
    title: String,
    summary: String,
    icon: ImageVector,
    value: String? = null,
    isError: Boolean = false,
) {
    BasicComponent(startAction = { SettingsLeadingIcon(icon) },
        endActions = {
            if (value != null) Text(value, fontSize = 14.sp, textAlign = TextAlign.End,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f, fill = false))
        },
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        SettingsName(title)
        if (summary.isNotBlank()) SettingsHint(summary, isError = isError)
    }
}

@Composable
internal fun SettingsButton(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = if (destructive) ButtonDefaults.buttonColors(
        color = MiuixTheme.colorScheme.error, contentColor = MiuixTheme.colorScheme.onError,
    ) else ButtonDefaults.buttonColorsPrimary()
    Button(onClick = com.ohmyfly.ui.hapticClick(onClick), modifier = modifier,
        indication = com.ohmyfly.ui.appPressIndication(),
        enabled = enabled, colors = colors, minHeight = 48.dp, cornerRadius = AppCorners.Control) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            // 图标保留原尺寸，文字只在剩余宽度内缩放。
            Text(text, modifier = Modifier.weight(1f, fill = false),
                autoSize = TextAutoSize.StepBased(13.sp, 15.sp, 0.5.sp), fontWeight = FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
