// 仅分享应用私有缓存中的配置文件，通过临时 URI 读取授权交给系统分享页。
package com.ohmyfly.app

import android.content.ClipData
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal suspend fun ComponentActivity.shareCatalogExport(text: String, fileName: String) {
    val file = withContext(Dispatchers.IO) {
        val directory = File(cacheDir, "catalog-exports")
        check(directory.isDirectory || directory.mkdirs()) { "无法建立导出目录" }
        // 使用私有子目录隔离同日同数量的分享，外部看到的名称始终一致。
        directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }
            ?.forEach { it.deleteRecursively() }
        val batch = File(directory, UUID.randomUUID().toString())
        check(batch.mkdir()) { "无法创建本次分享目录" }
        File(batch, fileName).apply { writeText(text) }
    }
    val uri = FileProvider.getUriForFile(this, "$packageName.catalog.exports", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = when (file.extension) {
            "yaml" -> "application/yaml"
            "json" -> "application/json"
            else -> "text/plain"
        }
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, file.name)
        clipData = ClipData.newRawUri("配置文件", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(intent, "分享配置文件"))
}
