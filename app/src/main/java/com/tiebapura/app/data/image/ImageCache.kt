package com.tiebapura.app.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.net.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * 自建图片管线（对齐鸿蒙「图片加载治理」的语义）。
 *
 * 三层：**内存 LRU → 磁盘 → 网络**，外加 HASH 归一 key 与命名空间 `g_/pv_/o_`。
 *
 * 两级消费模式（解决「滚回去先灰一下」）：
 * - 正常模式：内存 → 磁盘 → 网络；
 * - **`diskOnly`**：内存 → 磁盘，**绝不发网络**。列表滚动时用这个 ——
 *   滚动中不抢带宽，但「之前下载过的图」仍能从磁盘立即出图，不会退回灰格。
 */
object ImageCache {

    private const val IMAGE_UA =
        "Mozilla/5.0 (Linux; Android 13; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Mobile Safari/537.36"

    private const val NS_THUMB = "g_"
    private const val NS_PREVIEW = "pv_"
    private const val NS_ORIGIN = "o_"

    /** 单次调用内只尝试一次：失败要**快速返回**，长 delay 会让 UI 一直卡在灰格 */
    private val RETRY_DELAYS = listOf(0L)

    private var diskDir: java.io.File? = null

    @Volatile
    private var appContext: Context? = null

    private val prefetchJobs = ConcurrentHashMap<String, Job>()
    private val prefetchStarted = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    @Volatile
    private var originalGateAt: Long = 0
    @Volatile
    private var originalGateValue: Boolean = false

    /** 内存缓存：按可用堆取 1/8（下限 32MB / 上限 96MB）。24MB 太小，滚两屏就淘汰 → 回滚灰闪 */
    private val memory = object : LruCache<String, Bitmap>(memoryBudgetBytes()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /**
     * 共享在途下载：下载跑在进程级 [prefetchScope] 而不是调用方协程里。
     * 调用方（卡片滚出屏幕被取消等）的取消只结束自己的等待，**不会**把其它等同一张图的
     * 调用方一起判成失败；仅在没有任何等待者且不是后台预取任务时，才取消真实请求
     * 把图片通道槽位让给屏上的图。
     */
    private class InFlight(val deferred: CompletableDeferred<Bitmap?>) {
        @Volatile
        var job: Job? = null
    }

    private val inFlight = ConcurrentHashMap<String, InFlight>()
    private val inFlightWaiters = ConcurrentHashMap<String, Int>()
    private val prefetchInFlightKeys = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    // ---------------- 预取：停稳后抢在下一次上屏之前把图拉进内存/磁盘 ----------------
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /**
     * 预取并发 8（原 2 等于没预取）：
     * 一屏 36 张图，2 并发要十几轮才轮完，用户早就滑过去了。
     * 8 并发 ≈ 两屏的提前量能在 1s 内铺完，同时仍低于图片通道的 12/主机上限。
     */
    private val prefetchSlots = Semaphore(8)
    private val prefetchKeys = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    /** 调试计数：只打印前 30 条下载明细（`TP_DL`），避免刷屏 */
    private val dlCount = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * 低优先级预取（不阻塞调用方、失败静默）。
     *
     * 只用于「当前屏之后」的条目：滚动停止 300ms 后触发，带宽让给可见内容。
     */
    fun prefetch(url: String, ns: String = NS_THUMB, targetWidthPx: Int = 0, allowPlaceholder: Boolean = false) {
        if (url.isEmpty()) return
        val key = keyOf(ImageUrlResizer.resize(url, targetWidthPx), ns)
        if (memory.get(key) != null) return
        // 队列/在途去重 key 必须与真实缓存 key 一致：原实现用未改写的 URL 算 key，
        // 预取 360 档与卡片显示 240/360 档同名不同 key → 重复下载。
        if (!prefetchKeys.add(key)) return
        val job = prefetchScope.launch {
            try {
                prefetchSlots.withPermit {
                    prefetchStarted.add(key)
                    if (memory.get(key) == null) {
                        prefetchInFlightKeys.add(key)
                        try {
                            load(url, ns, targetWidthPx, allowPlaceholder)
                        } finally {
                            prefetchInFlightKeys.remove(key)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 预取失败不影响任何 UI
            } finally {
                prefetchStarted.remove(key)
                prefetchKeys.remove(key)
                prefetchJobs.remove(key)
            }
        }
        if (job.isActive) prefetchJobs[key] = job
    }

    /** 退页时丢弃「排队未开始」的预取（in-flight 下载不取消，避免已发出的流量浪费） */
    fun cancelPendingPrefetch() {
        val iter = prefetchJobs.entries.iterator()
        while (iter.hasNext()) {
            val (key, job) = iter.next()
            if (!prefetchStarted.contains(key)) {
                job.cancel()
                prefetchKeys.remove(key)
                iter.remove()
            }
        }
    }

    fun init(context: android.content.Context) {
        appContext = context.applicationContext
        if (diskDir != null) return
        diskDir = java.io.File(context.cacheDir, "img").apply { mkdirs() }
    }

    fun namespaceOf(original: Boolean, preview: Boolean): String = when {
        original -> NS_ORIGIN
        preview -> NS_PREVIEW
        else -> NS_THUMB
    }

    // ==================== M4：原图档 / 720 / 验证路径 / WiFi 门禁 ====================

    /** 已验证的本地缓存文件路径（内存不落盘则无；命中占位图返回 null） */
    fun getVerifiedPath(url: String, ns: String = NS_THUMB, targetWidthPx: Int = 0): String? {
        if (url.isEmpty()) return null
        val effectiveUrl = ImageUrlResizer.resize(url, targetWidthPx)
        val key = keyOf(effectiveUrl, ns)
        val disk = diskFile(key) ?: return null
        if (!disk.exists() || disk.length() <= 64) return null
        // 占位图校验（200/238 且字节 ≤ 6000）：命中则不认作可用缓存
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(disk.absolutePath, opts)
            if (isPlaceholderBounds(opts.outWidth, opts.outHeight, disk.length())) return null
        }
        return disk.absolutePath
    }

    /** 720 高清档本地路径（命名空间 `pv_`） */
    fun getPreviewCachedPath(url: String): String? = getVerifiedPath(url, NS_PREVIEW)

    /** 原图档本地路径（命名空间 `o_`，独立命名空间防与省流档同 HASH 撞名） */
    fun getOriginalCachedPath(url: String): String? = getVerifiedPath(url, NS_ORIGIN)

    /** 拉取 720 高清档（`pv_` 命名空间） */
    suspend fun resolvePreviewBitmap(url: String, targetWidthPx: Int = 0): Bitmap? =
        load(url, NS_PREVIEW, targetWidthPx, allowPlaceholder = false)

    /** 拉取原图档（`o_` 命名空间） */
    suspend fun resolveOriginalBitmap(url: String): Bitmap? =
        load(url, NS_ORIGIN, 0, allowPlaceholder = false)

    /** 原图网络许可：总开关 + 仅 WiFi 子开关（3s 节流，WiFi 断开及时回落） */
    fun originalAllowed(): Boolean {
        val now = System.currentTimeMillis()
        if (now - originalGateAt < 3000L) return originalGateValue
        val enabled = runCatching { SettingsStore.imageOriginal() }.getOrDefault(false)
        val wifiOnly = runCatching { SettingsStore.imageOriginalWifiOnly() }.getOrDefault(false)
        val allowed = enabled && (!wifiOnly || isOnWifi())
        originalGateValue = allowed
        originalGateAt = now
        return allowed
    }

    fun invalidateOriginalGate() {
        originalGateAt = 0
    }

    private fun isOnWifi(): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(false)
    }

    private fun isPlaceholderBounds(w: Int, h: Int, byteSize: Long): Boolean {
        if (w != h || (w != 200 && w != 238)) return false
        return byteSize in 1..6_000
    }

    fun cached(url: String, ns: String = NS_THUMB, targetWidthPx: Int = 0): Bitmap? =
        memory.get(keyOf(ImageUrlResizer.resize(url, targetWidthPx), ns))

    /**
     * @param diskOnly 只用内存/磁盘，**不发网络**（列表滚动中调用）
     */
    suspend fun load(
        url: String,
        ns: String = NS_THUMB,
        targetWidthPx: Int = 0,
        allowPlaceholder: Boolean = false,
        diskOnly: Boolean = false,
    ): Bitmap? {
        if (url.isEmpty()) return null
        // CDN 尺寸改写后再算 key：同一张图的不同档位各自缓存，互不污染
        val effectiveUrl = ImageUrlResizer.resize(url, targetWidthPx)
        val key = keyOf(effectiveUrl, ns)
        memory.get(key)?.let { return it }

        // in-flight 合流：同一 key 只发一次（diskOnly 不参与合流，避免等一个网络请求）
        if (diskOnly) {
            val r = fetch(effectiveUrl, targetWidthPx, key, true)
            return if (r.first != null && !allowPlaceholder && isPlaceholder(r.first!!, r.second)) null else r.first
        }

        val entry = joinInFlight(key, effectiveUrl, targetWidthPx, allowPlaceholder)
        return try {
            entry.deferred.await()
        } catch (e: CancellationException) {
            // 调用方被取消（卡片滚出屏幕等）：只退出自己的等待，不牵连共享下载
            releaseWaiter(key, entry)
            throw e
        }
    }

    /** 加入（或创建）共享在途下载；创建者在进程级 scope 里跑，不随调用方取消 */
    private fun joinInFlight(
        key: String,
        effectiveUrl: String,
        targetWidthPx: Int,
        allowPlaceholder: Boolean,
    ): InFlight {
        val existing = inFlight[key]
        if (existing != null) {
            inFlightWaiters.merge(key, 1, Int::plus)
            return existing
        }
        val deferred = CompletableDeferred<Bitmap?>()
        val newEntry = InFlight(deferred)
        val prev = inFlight.putIfAbsent(key, newEntry)
        if (prev != null) {
            // 并发创建失败：由别人领头
            inFlightWaiters.merge(key, 1, Int::plus)
            return prev
        }
        inFlightWaiters.merge(key, 1, Int::plus)
        newEntry.job = prefetchScope.launch {
            var bitmap: Bitmap? = null
            try {
                var byteSize = 0
                for (delayMs in RETRY_DELAYS) {
                    val r = fetch(effectiveUrl, targetWidthPx, key, false)
                    bitmap = r.first
                    byteSize = r.second
                    if (bitmap != null) break
                }
                if (bitmap != null && !allowPlaceholder && isPlaceholder(bitmap, byteSize)) {
                    bitmap = null
                }
                if (bitmap != null) {
                    memory.put(key, bitmap)
                } else {
                    android.util.Log.w("TP_IMG", "load failed: $effectiveUrl (key=$key)")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                bitmap = null
            } finally {
                inFlight.remove(key, newEntry)
                inFlightWaiters.remove(key)
                deferred.complete(bitmap)
            }
        }
        return newEntry
    }

    private fun releaseWaiter(key: String, entry: InFlight) {
        val left = inFlightWaiters.computeIfPresent(key) { _, v -> if (v <= 1) null else v - 1 }
        if (left == null && !prefetchInFlightKeys.contains(key)) {
            // 最后一个等待者走了且不是预取在跑：取消真实请求，把槽位让给屏上的图
            inFlight.remove(key, entry)
            entry.job?.cancel()
        }
    }

    /** 返回 `(解码后的位图, 原始字节数)` —— 字节数给占位图判据用 */
    private suspend fun fetch(
        url: String,
        targetWidthPx: Int,
        key: String,
        diskOnly: Boolean,
    ): Pair<Bitmap?, Int> = withContext(Dispatchers.IO) {
        // URL 归一（对齐鸿蒙 `normalizePostImageUrl`）：
        //   1) 协议相对补 https；2) 明文 http 升 https（Android 9+ 默认禁明文）；
        //   3) **贴吧老域 tiebapic → imgsrc**：同一 hash 的官方镜像，
        //      老域在部分网络下会返回防盗链占位图（那个「贴」字图）或被限速。
        val normalized = run {
            var u = url
            if (u.startsWith("//")) u = "https:$u"
            if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
            if (u.startsWith("https://tiebapic.baidu.com/")) {
                u = u.replace("tiebapic.baidu.com", "imgsrc.baidu.com")
            }
            u
        }

        val disk = diskFile(key)
        val fromDisk: ByteArray? = if (disk != null && disk.exists() && disk.length() > 64) {
            runCatching { disk.readBytes() }.getOrNull()
        } else {
            null
        }

        val bytesArr: ByteArray = fromDisk ?: run {
            if (diskOnly) return@withContext null to 0
            val t0 = android.os.SystemClock.elapsedRealtime()
            val downloaded = runCatching {
                HttpClient.getBytes(
                    url = normalized,
                    headers = mapOf(
                        // CDN 对 `okhttp/4.x` 这类非浏览器 UA 会按低速档发
                        "User-Agent" to IMAGE_UA,
                        "Accept" to "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                        "Referer" to "https://tieba.baidu.com/",
                    ),
                )
            }.getOrNull() ?: return@withContext null to 0
            if (downloaded.size >= 64 && disk != null) {
                runCatching { disk.writeBytes(downloaded) }
            }
            downloaded
        }

        if (bytesArr.size < 64) return@withContext null to 0

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytesArr, 0, bytesArr.size, bounds)
        val w = bounds.outWidth
        if (w <= 0) return@withContext null to 0

        val opts = BitmapFactory.Options().apply {
            inSampleSize = if (targetWidthPx > 0 && w > targetWidthPx) {
                var s = 1
                while (w / (s * 2) >= targetWidthPx) s *= 2
                s
            } else {
                1
            }
        }
        BitmapFactory.decodeByteArray(bytesArr, 0, bytesArr.size, opts) to bytesArr.size
    }

    /**
     * 占位图识别：贴吧 CDN 的「贴」字占位图实测为 **200×200 / 238×238 且只有 3.8~4.3KB**。
     *
     * 判据改成「尺寸 + 字节数」——原实现用「16 点灰阶」会把**黑白真图**（漫画、黑白照片）
     * 误杀成占位，列表里表现为整格不显示；而缩略档（srcPic）尺寸更小、更容易撞上这个坑。
     * 头像档请传 `allowPlaceholder = true` 完全跳过。
     */
    private fun isPlaceholder(bitmap: Bitmap, byteSize: Int): Boolean {
        val w = bitmap.width
        if (w != bitmap.height || (w != 200 && w != 238)) return false
        // 真图即使 200×200 也远超 6KB；占位图只有 3.8~4.3KB
        return byteSize in 1..6_000
    }

    /**
     * 头像端点：`himg.bdimg.com/sys/portrait[h]/item/tb.1.xxxx?t=<秒级时间戳>`。
     * `t` 由服务端**随数据每次变化**，按整 URL 取 key 会永远 miss —— 整批头像反复重下，
     * 把图片通道的并发槽占满，宫格大图被挤到队尾（「宫格慢」的隐性原因）。
     */
    private val AVATAR_ITEM = Regex("""/portrait[h]?/item/([^?/]+)""")

    /**
     * 缓存 key：**头像按 hash 归一**（下载仍用带 `t` 的原 URL，签名合法），
     * 其它图按整 URL（贴吧帖子图 URL 稳定，且不同档位必须分开缓存）。
     */
    private fun keyOf(url: String, ns: String): String {
        AVATAR_ITEM.find(url)?.let { m ->
            return ns + "av_" + md5Hex(m.groupValues[1])
        }
        return ns + md5Hex(url)
    }

    private fun md5Hex(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun diskFile(key: String): java.io.File? = diskDir?.let { java.io.File(it, "$key.img") }

    private fun memoryBudgetBytes(): Int {
        val max = Runtime.getRuntime().maxMemory()
        return (max / 8).coerceIn(32L * 1024 * 1024, 96L * 1024 * 1024).toInt()
    }
}
