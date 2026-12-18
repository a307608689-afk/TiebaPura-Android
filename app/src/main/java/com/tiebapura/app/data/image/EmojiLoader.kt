package com.tiebapura.app.data.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.tiebapura.app.data.net.HttpClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * 表情图片加载（对齐鸿蒙 `EmojiLoader.ets`，F-203）：
 * - 三级读取：内存 Bitmap LRU → 磁盘缓存（filesDir/emoji）→ 内置 assets/emoji → 网络；
 * - 双源候选：jsDelivr 高清 90×90 ↔ 官方 tb2/tb1 CDN（30×30）互备；
 * - **防盗链必须走自建下载**（带 Referer + 浏览器 UA）；
 * - 失败返回 null，UI 退回 `[中文名]` 文本占位。
 */
object EmojiLoader {

    private const val EMOJI_HD_BASE = "https://cdn.jsdelivr.net/gh/microlong666/tieba_mobile_emotions/"
    private const val EMOJI_TB2_BASE = "https://tb2.bdstatic.com/tb/editor/images/client/"
    private const val EMOJI_TB1_BASE = "https://tb1.bdstatic.com/tb/editor/images/client/"
    private const val CACHE_MAX = 400
    private const val EMOJI_UA = "Mozilla/5.0 (Linux; Android 14) BaiduTiebaClient/12.50.1.1"
    private const val ASSET_DIR = "emoji"

    private val cache = object : LruCache<String, Bitmap>(CACHE_MAX) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: android.content.Context? = null

    @Volatile
    private var diskDir: java.io.File? = null

    fun init(context: android.content.Context) {
        val ctx = context.applicationContext
        appContext = ctx
        diskDir = java.io.File(ctx.filesDir, "emoji").apply { if (!exists()) mkdirs() }
    }

    fun get(url: String): Bitmap? = cache.get(url)

    fun has(url: String): Boolean = cache.get(url) != null

    /** 从黄豆 URL 提取表情 id（HD / tb2 / tb1 形态；非黄豆返回 null） */
    private fun emojiIdOf(url: String): Int? {
        val idx = url.indexOf("image_emoticon")
        if (idx < 0) return null
        var end = idx + "image_emoticon".length
        while (end < url.length && url[end].isDigit()) end++
        val digits = url.substring(idx + "image_emoticon".length, end)
        val id = if (digits.isEmpty()) 1 else digits.toIntOrNull() ?: return null
        return if (id >= 1) id else null
    }

    private fun readDisk(id: Int): Bitmap? {
        val dir = diskDir ?: return null
        val f = java.io.File(dir, "emoticon_$id.png")
        if (!f.exists() || f.length() <= 0L) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    private fun writeDisk(id: Int, bytes: ByteArray) {
        val dir = diskDir ?: return
        runCatching {
            val tmp = java.io.File(dir, "emoticon_$id.png.tmp")
            tmp.writeBytes(bytes)
            val dst = java.io.File(dir, "emoticon_$id.png")
            if (!tmp.renameTo(dst)) {
                dst.writeBytes(bytes)
                tmp.delete()
            }
        }
    }

    private fun readAsset(id: Int): Bitmap? {
        val ctx = appContext ?: return null
        return runCatching {
            ctx.assets.open("$ASSET_DIR/emoticon_$id.png").use { ins ->
                BitmapFactory.decodeStream(ins)
            }
        }.getOrNull()
    }

    private fun candidates(url: String): List<String> {
        val list = ArrayList<String>()
        list.add(url)
        if (!url.contains("image_emoticon")) return list
        val hdPrefix = EMOJI_HD_BASE
        val tb2Prefix = EMOJI_TB2_BASE
        val tb1Prefix = EMOJI_TB1_BASE
        var id: Int? = null
        when {
            url.startsWith(hdPrefix) && url.endsWith(".png") -> {
                val file = url.substring(hdPrefix.length, url.length - 4)
                if (file.startsWith("image_emoticon")) {
                    val s = file.substring("image_emoticon".length)
                    id = if (s.isEmpty()) 1 else s.toIntOrNull()
                }
            }
            url.startsWith(tb2Prefix) && url.endsWith(".png") -> {
                val file = url.substring(tb2Prefix.length, url.length - 4)
                if (file.startsWith("image_emoticon")) {
                    val s = file.substring("image_emoticon".length)
                    id = if (s.isEmpty()) 1 else s.toIntOrNull()
                }
            }
            url.startsWith(tb1Prefix) && url.endsWith(".png") -> {
                val file = url.substring(tb1Prefix.length, url.length - 4)
                if (file.startsWith("image_emoticon")) {
                    val s = file.substring("image_emoticon".length)
                    id = if (s.isEmpty()) 1 else s.toIntOrNull()
                }
            }
        }
        val emojiId = id
        if (emojiId != null && emojiId >= 1) {
            val hdFile = if (emojiId == 1) "image_emoticon" else "image_emoticon$emojiId"
            val hdUrl = "$EMOJI_HD_BASE$hdFile.png"
            val tb2Url = "$EMOJI_TB2_BASE" + "image_emoticon$emojiId.png"
            val tb1Url = "$EMOJI_TB1_BASE" + "image_emoticon$emojiId.png"
            for (c in listOf(hdUrl, tb2Url, tb1Url)) {
                if (c != url && !list.contains(c)) list.add(c)
            }
        }
        return list
    }

    /** 加载表情（失败返回 null，不抛错；同 URL in-flight 合流） */
    suspend fun ensure(url: String): Bitmap? {
        if (url.isEmpty()) return null
        cache.get(url)?.let { return it }
        val existing = inFlight[url]
        if (existing != null) return existing.await()
        val deferred = CompletableDeferred<Bitmap?>()
        val prev = inFlight.putIfAbsent(url, deferred)
        if (prev != null) return prev.await()
        try {
            var result: Bitmap? = null
            val emojiId = emojiIdOf(url)
            // ① 磁盘缓存（联网用过一次后永久离线可用）
            if (emojiId != null) {
                val fromDisk = readDisk(emojiId)
                if (fromDisk != null) {
                    cache.put(url, fromDisk)
                    deferred.complete(fromDisk)
                    return fromDisk
                }
                // ② 内置离线包（assets/emoji，首装断网也可用）
                val fromAsset = readAsset(emojiId)
                if (fromAsset != null) {
                    cache.put(url, fromAsset)
                    deferred.complete(fromAsset)
                    return fromAsset
                }
            }
            // ③ 网络三级候选（成功后落盘）
            for (candidate in candidates(url)) {
                val bytes = runCatching {
                    HttpClient.getBytes(
                        url = candidate,
                        headers = mapOf(
                            "Referer" to "https://tieba.baidu.com/",
                            "User-Agent" to EMOJI_UA,
                            "Accept" to "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                        ),
                    )
                }.getOrNull()
                if (bytes == null || bytes.isEmpty()) continue
                val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                if (bmp != null) {
                    result = bmp
                    cache.put(url, bmp)
                    if (emojiId != null) writeDisk(emojiId, bytes)
                    break
                }
            }
            deferred.complete(result)
            return result
        } catch (e: Exception) {
            deferred.complete(null)
            return null
        } finally {
            inFlight.remove(url, deferred)
        }
    }

    fun prefetch(urls: Collection<String>) {
        for (u in urls) {
            if (u.isEmpty() || has(u) || inFlight.containsKey(u)) continue
            scope.launch { ensure(u) }
        }
    }
}
