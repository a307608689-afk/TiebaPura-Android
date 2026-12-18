package com.tiebapura.app.ui.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.net.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 保存图片到系统相册（F-166）：
 * 优先本地 `o_` 原图 → `pv_` 720 → `g_` 360，都 miss 才网络下载原图；
 * 统一走 `MediaStore.Images.Media.insertImage`（Android 10+ 分区存储无需权限）。
 */
object ImageSaver {

    private const val UA = "Mozilla/5.0 (Linux; Android 14) BaiduTiebaClient/12.50.1.1"

    suspend fun save(context: Context, url: String, originUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val origin = originUrl.ifEmpty { url }
                val path = ImageCache.getOriginalCachedPath(origin)
                    ?: ImageCache.getPreviewCachedPath(url)
                    ?: ImageCache.getVerifiedPath(url, ImageCache.namespaceOf(original = false, preview = false))
                val bitmap: Bitmap = if (path != null) {
                    BitmapFactory.decodeFile(path)
                        ?: throw IllegalStateException("本地图片解码失败")
                } else {
                    val bytes = HttpClient.getBytes(
                        url = origin,
                        headers = mapOf(
                            "Referer" to "https://tieba.baidu.com/",
                            "User-Agent" to UA,
                            "Accept" to "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                        ),
                    )
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: throw IllegalStateException("图片解码失败")
                }
                val name = "TiebaPura_${System.currentTimeMillis()}.jpg"
                @Suppress("DEPRECATION")
                val uri = MediaStore.Images.Media.insertImage(
                    context.contentResolver,
                    bitmap,
                    name,
                    "TiebaPura",
                )
                if (uri.isNullOrEmpty()) throw IllegalStateException("写入相册失败")
            }
        }
}
