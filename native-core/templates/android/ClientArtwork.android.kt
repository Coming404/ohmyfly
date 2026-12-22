// Android 端客户端 Logo 使用 drawable-nodpi 资源，资源缺失立即报错。
package com.ohmyfly.templates

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource

@Composable
internal actual fun ClientArtwork(key: String, modifier: Modifier) {
    val context = LocalContext.current
    val resource = remember(context, key) {
        val name = "client_" + key.lowercase().replace('-', '_')
        context.resources.getIdentifier(name, "drawable", context.packageName).also {
            check(it != 0) { "缺少客户端图标资源：$key" }
        }
    }
    Image(painterResource(resource), contentDescription = key, modifier = modifier)
}
