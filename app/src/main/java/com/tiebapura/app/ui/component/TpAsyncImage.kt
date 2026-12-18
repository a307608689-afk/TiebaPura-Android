package com.tiebapura.app.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.diag.DiagBeacon
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import kotlinx.coroutines.delay

/** 图片加载三态：加载中 / 就绪 / 失败（失败要能回退到首字母等兜底，不能停在骨架色） */
sealed interface ImgState {
    data object Loading : ImgState
    data class Ready(val bitmap: android.graphics.Bitmap) : ImgState
    data object Failed : ImgState
}

/**
 * 图片显示（自建管线，**不用 Coil**）。
 *
 * 两条关键策略：
 * 1. **滚动中 `paused = true`**：不发网络请求，但**仍从磁盘取**（`diskOnly`）——
 *    所以「滚回去」时凡下载过的图都立即出，不再先灰一下；
 * 2. **就绪淡入 140ms**：从灰到图不是硬切；缓存命中时（初始即 Ready）不动画，不闪。
 */
@Composable
fun TpAsyncImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    namespace: String = ImageCache.namespaceOf(original = false, preview = false),
    targetWidth: Dp = 0.dp,
    allowPlaceholder: Boolean = false,
    /** 列表滚动中传 true：暂停**网络**请求（磁盘/内存照用）；头像不传，始终可下网络 */
    paused: Boolean = false,
    /**
     * 错峰启动（毫秒）。宫格里第 2/3 张稍后开始，让**第一张先出**——
     * 三张同时抢带宽时，用户看到的是"三张都灰"，错峰后是"一张接一张出"。
     */
    startDelayMs: Long = 0,
    /** 整卡揭示：为 false 时即使加载完成也保持透明（由父级统一放行） */
    visible: Boolean = true,
    /** 加载状态回调（卡片用来协调「整卡一起揭示」） */
    onStateChange: ((ImgState) -> Unit)? = null,
    fallback: @Composable BoxScope.() -> Unit = {},
) {
    val targetPx = with(LocalDensity.current) { targetWidth.roundToPx() }

    val state by produceState<ImgState>(
        initialValue = ImageCache.cached(url, namespace, targetPx)?.let { ImgState.Ready(it) }
            ?: ImgState.Loading,
        key1 = url,
        key2 = namespace,
        // paused 参与 key：滚动停止后重启协程，才开始走网络
        key3 = targetPx to paused,
    ) {
        if (value is ImgState.Ready) return@produceState
        if (startDelayMs > 0) delay(startDelayMs)
        // 滚动中：先吃内存/磁盘（下载过的立即出图），**再延迟 400ms 兜底走网络** ——
        // 快速滑动时卡片早已滚出屏幕、本协程被取消，不会浪费请求；
        // 慢滑或短暂停留则会正常填图，避免「滑过的地方永远是灰的、回滚还得等」。
        if (paused) {
            val local = ImageCache.load(
                url = url,
                ns = namespace,
                targetWidthPx = targetPx,
                allowPlaceholder = allowPlaceholder,
                diskOnly = true,
            )
            if (local != null) {
                value = ImgState.Ready(local)
                return@produceState
            }
            // 150ms（原 400ms）：慢滑/短暂停顿时更快补图；快速滑动时协程早已随卡片
            // 滚出屏幕被取消，不会真的发请求。
            delay(150)
            val bmp = ImageCache.load(
                url = url,
                ns = namespace,
                targetWidthPx = targetPx,
                allowPlaceholder = allowPlaceholder,
            )
            if (bmp != null) value = ImgState.Ready(bmp)
            return@produceState
        }
        // 两轮、间隔 600ms：图片不值得长时间重试，失败由 fallback 兜底，下次组合自动重来。
        // 原 1.5s 会让偶发占位图/限流失败的那张宫格图明显慢一拍。
        repeat(2) { round ->
            val bmp = ImageCache.load(
                url = url,
                ns = namespace,
                targetWidthPx = targetPx,
                allowPlaceholder = allowPlaceholder,
            )
            if (bmp != null) {
                value = ImgState.Ready(bmp)
                return@produceState
            }
            if (round == 0) delay(600)
        }
        value = ImgState.Failed
        if (DiagBeacon.enabled) {
            DiagBeacon.event("img", "fail", "kind=single&url=${shortImageUrl(url)}")
        }
    }

    LaunchedEffect(state) { onStateChange?.invoke(state) }

    val fade by animateFloatAsState(
        targetValue = if (visible && state is ImgState.Ready) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 160 else 0),
        label = "tpImageFade",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val s = state
        when (s) {
            // 加载中不显示任何兜底内容（头像只露出外层中性骨架圆）
            ImgState.Loading -> Unit
            // 失败才显示调用方给的兜底（头像统一为人形图标）
            ImgState.Failed -> fallback()
            is ImgState.Ready -> Image(
                bitmap = s.bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = fade },
            )
        }
    }
}

/** 诊断用短 URL：去 query + 只留尾段（避免把签名 / 长 query 写进日志） */
private fun shortImageUrl(u: String): String {
    val s = u.substringBefore('?')
    return if (s.length > 96) s.takeLast(96) else s
}

/** 头像占位人形图标（统一中性样式）：加载中不显示，失败/无头像时显示；图标直径约容器 0.52 倍 */
@Composable
fun AvatarPlaceholder(diameter: Dp, modifier: Modifier = Modifier) {
    Icon(
        imageVector = TpIcons.Person,
        contentDescription = null,
        tint = TpTheme.colors.textTertiary,
        modifier = modifier.size(diameter * 0.52f),
    )
}

/** 贴吧图片 URL 三级解析：原图 → 720 → 缩略（缺一退一），对应命名空间 `o_ / pv_ / g_` */
object TiebaImageUrls {

    data class Resolved(val url: String, val namespace: String)

    /** 帖子内容段（PbContent）：src 缩略 / bigSrc 720 / originSrc 原图 */
    fun fromContent(
        src: String,
        bigSrc: String,
        cdnSrc: String,
        bigCdnSrc: String,
        originSrc: String,
        wantOriginal: Boolean,
    ): Resolved? {
        if (wantOriginal && originSrc.isNotEmpty()) return Resolved(originSrc, ImageCache.namespaceOf(true, false))
        if (bigCdnSrc.isNotEmpty()) return Resolved(bigCdnSrc, ImageCache.namespaceOf(false, true))
        if (cdnSrc.isNotEmpty()) return Resolved(cdnSrc, ImageCache.namespaceOf(false, false))
        if (bigSrc.isNotEmpty()) return Resolved(bigSrc, ImageCache.namespaceOf(false, true))
        if (src.isNotEmpty()) return Resolved(src, ImageCache.namespaceOf(false, false))
        return null
    }

    /** 列表卡（PbMedia）：srcPic 缩略 → bigPic 720 → originPic 原图 */
    fun fromMedia(srcPic: String, bigPic: String, originPic: String, wantOriginal: Boolean): Resolved? {
        if (wantOriginal && originPic.isNotEmpty()) return Resolved(originPic, ImageCache.namespaceOf(true, false))
        if (bigPic.isNotEmpty()) return Resolved(bigPic, ImageCache.namespaceOf(false, true))
        if (srcPic.isNotEmpty()) return Resolved(srcPic, ImageCache.namespaceOf(false, false))
        return null
    }
}
