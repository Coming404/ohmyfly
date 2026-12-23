// iOS 端客户端 Logo 直接读取已加入 Assets.xcassets 的同名图像集。
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.ohmyfly.templates

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.UIKitView
import platform.UIKit.UIImage
import platform.UIKit.UIImageView
import platform.UIKit.UIViewContentMode

@Composable
internal actual fun ClientArtwork(key: String, modifier: Modifier) {
    UIKitView(
        factory = {
            UIImageView().apply {
                contentMode = UIViewContentMode.UIViewContentModeScaleAspectFit
                image = UIImage.imageNamed(key)
            }
        },
        modifier = modifier.semantics { contentDescription = key },
        update = { view -> view.image = UIImage.imageNamed(key) },
    )
}
