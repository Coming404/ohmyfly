// 导入说明使用实际协议入口，示例只在编辑区为空且未聚焦时展示。
package com.ohmyfly.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ohmyfly.ui.settings.SettingsIcons
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ImportLinkExamples = listOf(
    "https://example.com/subscription", "http://example.com/subscription",
    "vmess://…", "vmess1://…", "vless://…", "ss://…", "ssr://…", "trojan://…",
    "hysteria://…", "hy://…", "hysteria2://…", "hy2://…", "tuic://…", "anytls://…",
    "wireguard://…", "wg://…", "snell://…", "mieru://…", "openvpn://…",
    "socks://…", "socks4://…", "socks5://…", "socks5+tls://…", "ssh://…",
    "tg://socks?…", "tg://http?…", "tg://https?…",
    "https://t.me/socks?…", "https://t.me/http?…", "https://t.me/https?…",
).joinToString("\n")

private val ImportYamlExample = """
proxies:
  - name: 示例节点
    type: socks5
    server: example.com
    port: 1080
""".trimIndent()

/** 提示与成功状态只用图标文字，错误和警告由既有 CatalogNotice 呈现。 */
@Composable
internal fun TowerImportMessage(text: String, semantic: StatusSemantic = StatusSemantic.Info) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
        StatusIcon(when (semantic) {
            StatusSemantic.Success -> DriftIcons.Check
            StatusSemantic.Pending -> SettingsIcons.Timer
            else -> SettingsIcons.Hint
        }, semantic, description = null)
        Text(text, fontSize = TowerImportMetrics.HintSize, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

/** YAML 是一整份配置，不与逐行链接混合；全部示例在同一编辑区内滚动查看。 */
@Composable
internal fun TowerImportExamples(modifier: Modifier) {
    val color = MiuixTheme.colorScheme.onSurfaceVariantSummary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TowerImportMetrics.CompactGap)) {
        TowerImportMessage("支持 HTTP(S) 订阅地址、协议链接和 YAML 正文（proxies / proxy-providers）")
        TowerImportMessage("地址和协议链接一行一条；YAML 正文单独导入并保留缩进")
        Text(ImportLinkExamples, fontSize = TowerImportMetrics.LabelSize, color = color)
        Text(ImportYamlExample, fontSize = TowerImportMetrics.LabelSize, color = color)
        TowerImportMessage("不支持 Telegram MTProxy（t.me/proxy、tg://proxy）")
        TowerImportMessage("示例中的省略号需替换为完整链接；除 Telegram 代理分享链接外，HTTP(S) 地址按订阅来源处理")
    }
}
