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
 * 关键策略：
 * - **缓存/预取命中直接出图**（初始即 `Ready`，不做淡入）；
 * - 首次网络加载完成才做一次短淡入（90ms），从灰底到图不硬切；
 * - `paused` 不再参与协程重启：滚动中照样从内存/磁盘/网络取图，预取提前备好的直接命中。
 */
@Composable
fun TpAsyncImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    namespace: String = ImageCache.namespaceOf(original = false, preview = false),
    targetWidth: Dp = 0.dp,
    allowPlaceholder: Boolean = false,
    /** 保留参数兼容旧调用方（不再暂停网络请求：滚动中也要立即可见） */
    paused: Boolean = false,
    /** 保留参数兼容旧调用方（不再人为错峰） */
    startDelayMs: Long = 0,
    /** 保留参数兼容旧调用方（不再整卡统一揭示） */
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
        key3 = targetPx,
    ) {
        if (value is ImgState.Ready) return@produceState
        // 两轮、间隔 400ms：图片不值得长时间重试，失败由 fallback 兜底，下次组合自动重来。
        // 不再先等 150ms/错峰：可见卡挂载即发起（共享在途下载，不会重复请求）。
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
            if (round == 0) delay(400)
        }
        value = ImgState.Failed
        if (DiagBeacon.enabled) {
            DiagBeacon.event("img", "fail", "kind=single&url=${shortImageUrl(url)}")
        }
    }

    LaunchedEffect(state) { onStateChange?.invoke(state) }

    // 首次组合即 Ready（内存/预取命中）→ animateFloatAsState 初始值就是 1，无淡入，当帧出图；
    // 只有从 Loading 变为 Ready 才做 90ms 淡入。
    val fade by animateFloatAsState(
        targetValue = if (visible && state is ImgState.Ready) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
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
