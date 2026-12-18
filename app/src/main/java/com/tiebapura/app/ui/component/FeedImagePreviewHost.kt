@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tiebapura.app.ui.component

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.tiebapura.app.data.image.ImageCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.pow

/**
 * 帖子外图片直开预览控制器（对齐鸿蒙 `FeedImagePreviewController`）：
 * 首页 / 吧主页卡片图片点击 → 这里一镜到底打开 `ImagePreviewLayer`，关闭飞回卡片格子。
 */
object FeedImagePreviewController {
    var onOpen: ((PreviewSession) -> Unit)? = null
    fun open(session: PreviewSession) {
        if (session.images.isEmpty()) return
        onOpen?.invoke(session)
    }
}

/**
 * 帖子外图片预览宿主（挂在 RootTabs 根层，盖在页面与底栏之上、路由层之下）：
 * 逻辑与详情页 morph 预览一致（位图预取 160ms → beginOpen → 260ms 入场；关闭当前页位图/当前页锚点
 * → 220ms 收回；无锚点走「向下轻移+缩小+淡出」降级；系统栏冻结/恢复）。
 */
@Composable
fun FeedImagePreviewHost(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var session by remember { mutableStateOf<PreviewSession?>(null) }
    var morphBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var closeHasSource by remember { mutableStateOf(false) }
    var hostSize by remember { mutableStateOf(IntSize.Zero) }
    val morphAnim = remember { Animatable(0f) }
    val gridTargetPx = with(density) { 110.dp.roundToPx() }
    val previewTargetPx = 720
    val windowW = with(density) { config.screenWidthDp.dp.toPx() }
    val windowH = with(density) { config.screenHeightDp.dp.toPx() }

    val stableStatusTopPx = WindowInsets.statusBarsIgnoringVisibility.getTop(density)
    LaunchedEffect(stableStatusTopPx) {
        DetailStatusBar.recordStable(stableStatusTopPx, with(density) { 1.dp.roundToPx() })
    }

    fun fitRect(aspect: Float): PreviewRect {
        val a = if (aspect > 0f) aspect else 1f
        val w = if (hostSize.width > 0) hostSize.width.toFloat() else windowW
        val h = if (hostSize.height > 0) hostSize.height.toFloat() else windowH
        val pageW = minOf(w, h * a)
        val pageH = pageW / a
        return PreviewRect((w - pageW) / 2f, (h - pageH) / 2f, pageW, pageH)
    }

    fun freezeStatusBar() {
        if (DetailStatusBar.frozen) return
        DetailStatusBar.visible =
            ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: true
        DetailStatusBar.freeze()
    }

    fun openPreview(s: PreviewSession) {
        val url = s.images.getOrNull(s.startIndex) ?: return
        // 飞行位图优先取锚点格当前显示的位图（与格子逐像素一致）；无锚点位图时回退缓存。
        // 单图卡显示 images[0]，多图宫格显示 imageThumbs[index]（见 ThreadCard.cardDisplayImageUrl）。
        val morphUrl = if (s.images.size <= 1) {
            url
        } else {
            s.thumbUrls.getOrNull(s.startIndex)?.takeIf { it.isNotEmpty() } ?: url
        }
        // 打开瞬间就并行预取最高清晰档（原图/原生全分辨率），不等 PreviewImage 挂载，
        // 缩短“先显示网格糊图→变清晰”的等待；与 PreviewImage 的 load 通过 inFlight 合流不重复下载。
        val fullUrl = s.origins.getOrNull(s.startIndex)?.takeIf { it.isNotEmpty() } ?: url
        val fullNs = ImageCache.namespaceOf(original = true, preview = false)
        scope.launch { runCatching { ImageCache.load(fullUrl, fullNs, 0, false) } }
        val anchor = PreviewMorphController.anchorOfSession(s, s.startIndex)
        val anchorBmp = PreviewMorphController.bitmapOfSession(s, s.startIndex)
        freezeStatusBar()
        scope.launch {
            val ns = ImageCache.namespaceOf(original = false, preview = false)
            fun cachedAny(u: String): Bitmap? =
                ImageCache.cached(u, ns, 0)
                    ?: ImageCache.cached(u, ns, gridTargetPx)
                    ?: ImageCache.cached(u, ns, 240)
                    ?: ImageCache.cached(u, ns, 360)
                    ?: ImageCache.cached(u, ns, 480)
                    ?: ImageCache.cached(u, ns, 580)
                    ?: ImageCache.cached(u, ns, 720)
                    ?: ImageCache.cached(u, ns, 960)
            var bmp = anchorBmp ?: cachedAny(morphUrl) ?: cachedAny(url)
            if (bmp == null && anchor != null) {
                bmp = runCatching {
                    withTimeoutOrNull(160) {
                        ImageCache.load(morphUrl, ns, gridTargetPx, false)
                    }
                }.getOrNull() ?: runCatching {
                    withTimeoutOrNull(160) {
                        ImageCache.load(url, ns, gridTargetPx, false)
                    }
                }.getOrNull()
            }
            val source = if (bmp != null) anchor else null
            morphBitmap = bmp
            val aspect = bmp?.let { if (it.height > 0) it.width.toFloat() / it.height else 1f } ?: 1f
            PreviewMorphController.beginOpen(s, source, fitRect(aspect))
            session = s
            if (source == null) return@launch
            morphAnim.snapTo(0f)
            PreviewMorphController.progress = 0f
            morphAnim.animateTo(1f, tween(260, easing = LinearOutSlowInEasing)) {
                PreviewMorphController.progress = value
            }
            PreviewMorphController.markVisible()
        }
    }

    fun closePreview() {
        val s = session ?: return
        val owner = PreviewMorphController.currentAnchorOwner
        val localIdx = PreviewMorphController.currentAnchorIndex
        val anchor = if (owner.isNotEmpty() && localIdx >= 0) {
            PreviewMorphController.anchorOf(s.host, owner, localIdx)
        } else null
        val anchorBmp = if (owner.isNotEmpty() && localIdx >= 0) {
            PreviewMorphController.bitmapOf(s.host, owner, localIdx)
        } else null
        val curUrl = PreviewMorphController.currentUrl.ifEmpty {
            s.images.getOrNull(PreviewMorphController.currentIndex).orEmpty()
        }
        val idx = if (localIdx >= 0) localIdx else PreviewMorphController.currentIndex
        val curDisplayUrl = if (s.images.size <= 1) {
            curUrl
        } else {
            s.thumbUrls.getOrNull(idx)?.takeIf { it.isNotEmpty() } ?: curUrl
        }
        val curOriginUrl = s.origins.getOrNull(idx)?.takeIf { it.isNotEmpty() } ?: curUrl
        val gNs = ImageCache.namespaceOf(original = false, preview = false)
        val pvNs = ImageCache.namespaceOf(original = false, preview = true)
        val oNs = ImageCache.namespaceOf(original = true, preview = false)
        fun cachedSizes(u: String, ns: String): Bitmap? {
            if (u.isEmpty()) return null
            return ImageCache.cached(u, ns, gridTargetPx)
                ?: ImageCache.cached(u, ns, 0)
                ?: ImageCache.cached(u, ns, 240)
                ?: ImageCache.cached(u, ns, 360)
                ?: ImageCache.cached(u, ns, 480)
                ?: ImageCache.cached(u, ns, 580)
                ?: ImageCache.cached(u, ns, 720)
                ?: ImageCache.cached(u, ns, 960)
        }
        val curBmp = anchorBmp
            ?: cachedSizes(curDisplayUrl, gNs)
            ?: cachedSizes(curUrl, gNs)
            ?: cachedSizes(curOriginUrl, oNs)
            ?: cachedSizes(curUrl, pvNs)
            ?: cachedSizes(curDisplayUrl, pvNs)
        if (curBmp != null) {
            morphBitmap = curBmp
            val aspect = if (curBmp.height > 0) curBmp.width.toFloat() / curBmp.height else 1f
            PreviewMorphController.setTarget(fitRect(aspect))
        } else {
            morphBitmap = null
        }
        // 无源或取不到飞行位图时走无锚点降级（淡出），避免用过期位图/黑块飞行
        val effectiveSource = if (anchor != null && curBmp != null) anchor else null
        closeHasSource = effectiveSource != null
        PreviewMorphController.beginClose(effectiveSource)
        scope.launch {
            morphAnim.snapTo(1f)
            PreviewMorphController.progress = 1f
            morphAnim.animateTo(0f, tween(220, easing = FastOutLinearInEasing)) {
                PreviewMorphController.progress = value
            }
            // 状态栏等落点动画结束后再恢复（配合页面状态栏冻结，避免飞行过程中底层页面位移）
            PreviewBarGuard.restoreIfLast()
            session = null
            PreviewMorphController.finishClose()
            delay(320)
            if (session == null) DetailStatusBar.unfreeze()
        }
    }

    DisposableEffect(Unit) {
        val prev = FeedImagePreviewController.onOpen
        FeedImagePreviewController.onOpen = { s -> openPreview(s) }
        onDispose {
            FeedImagePreviewController.onOpen = prev
        }
    }

    BackHandler(enabled = session != null) { closePreview() }

    val morphPhase = PreviewMorphController.phase
    val morphProgress = PreviewMorphController.progress
    val previewBgAlpha = when (morphPhase) {
        MorphPhase.Opening -> morphProgress
        MorphPhase.Closing -> if (PreviewMorphController.sourceRect == null) {
            morphProgress.coerceIn(0f, 1f).pow(0.7f)
        } else morphProgress
        else -> 1f
    }
    val previewImageAlpha = when (morphPhase) {
        MorphPhase.Opening -> 0f
        MorphPhase.Closing -> if (closeHasSource) 0f else morphProgress
        else -> 1f
    }
    val previewChromeAlpha = when (morphPhase) {
        MorphPhase.Opening, MorphPhase.Closing -> 0f
        else -> 1f
    }

    val cur = session
    // 宿主根 Box 常驻并实测窗口尺寸：fitRect 用真实根尺寸（替代 Configuration 推算，规避全面屏/分屏偏差）
    Box(modifier = modifier.fillMaxSize().onSizeChanged { hostSize = it }) {
        if (cur != null) {
            ImagePreviewLayer(
                visible = true,
                session = cur,
                bgAlpha = previewBgAlpha,
                imageAlpha = previewImageAlpha,
                chromeAlpha = previewChromeAlpha,
                initialBitmap = morphBitmap,
                galleryEnabled = false,
                onContentReady = {
                    if (PreviewMorphController.phase == MorphPhase.Preparing) {
                        PreviewMorphController.markVisible()
                    }
                },
                onDismiss = { closePreview() },
            )
            MorphLayer(
                bitmap = morphBitmap,
                cornerRadiusPx = with(density) { 18.dp.toPx() },
                modifier = Modifier,
            )
        }
    }
}
