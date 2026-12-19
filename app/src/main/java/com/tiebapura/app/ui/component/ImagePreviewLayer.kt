package com.tiebapura.app.ui.component

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.image.ImageUrlResizer
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.data.model.LocalMemeItem
import com.tiebapura.app.data.repository.LocalMemeStore
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * 图片预览层（F-161~F-168，页内覆盖层，控件对齐鸿蒙 ImagePreview）：
 * - 顶部左上：页码胶囊 `i / N`（深色玻璃 + 0.5 描边 + 阴影 + 圆角 26）；
 * - 底部右侧：关闭 / [九宫格·仅详情宿主] / 收藏 / 保存 四个 48dp 圆钮（深色玻璃 + 0.5 描边 + 阴影）；
 * - 点击图片显隐整套控件；进入时隐藏状态栏（保留导航），退出恢复；
 * - 双指缩放 / 双击 / 拖动 / 切页复位；±1/+2 预取；
 * - 双层交接：底层 `g_` 永不换 src，顶层 `pv_`/`o_` 延迟 60ms + 120ms 淡入（等 morph 交接完成后再升级）；
 * - 楼中楼单张（singlePreview）不挂翻页。
 */
@Composable
fun ImagePreviewLayer(
    visible: Boolean,
    session: PreviewSession?,
    bgAlpha: Float,
    imageAlpha: Float,
    chromeAlpha: Float,
    initialBitmap: Bitmap? = null,
    galleryEnabled: Boolean = false,
    onContentReady: () -> Unit = {},
    onGalleryButtonRect: (Rect) -> Unit = {},
    onOpenGallery: (Rect) -> Unit = {},
    onDismiss: () -> Unit,
) {
    if (!visible || session == null || session.images.isEmpty()) return
    val single = session.singlePreview
    val safeStart = session.startIndex.coerceIn(0, session.images.lastIndex)
    // 楼中楼单张（singlePreview）：预览列表只含当前这一张，不可左右滑（对齐鸿蒙）
    val images: List<String> = if (single) listOf(session.images[safeStart]) else session.images
    val origins: List<String> = if (single) listOf(session.origins.getOrNull(safeStart).orEmpty()) else session.origins
    val context = LocalContext.current
    val colors = TpTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val gridTargetPx = with(density) { 110.dp.roundToPx() }
    val previewTargetPx = 720

    PreviewSystemBars(hide = true)

    var controlsVisible by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var saving by remember { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    suspend fun doSave(url: String, origin: String) {
        saving = true
        val r = ImageSaver.save(context, url, origin)
        saving = false
        if (r.isSuccess) toast("已保存到相册") else toast("保存失败：${r.exceptionOrNull()?.message ?: "请重试"}")
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pending = pendingSave
        pendingSave = null
        if (granted && pending != null) {
            scope.launch { doSave(pending.first, pending.second) }
        } else if (!granted) {
            toast("需要存储权限才能保存图片")
        }
    }

    fun requestSave(url: String, origin: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingSave = url to origin
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        scope.launch { doSave(url, origin) }
    }

    fun collect(url: String, origin: String) {
        runCatching {
            LocalMemeStore.add(
                LocalMemeItem(
                    url = origin.ifEmpty { url },
                    thumb = url,
                    width = 0,
                    height = 0,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        }.onSuccess { toast("已收藏到本地") }.onFailure { toast("收藏失败，请重试") }
    }

    BackHandler(enabled = true) { onDismiss() }

    val controlsAlphaAnim by animateFloatAsState(
        targetValue = if (controlsVisible) chromeAlpha else 0f,
        animationSpec = tween(160),
        label = "previewControlsAlpha",
    )

    key(session) {
        val stream = session.stream
        var pImages by remember(session) { mutableStateOf(images) }
        var pOrigins by remember(session) { mutableStateOf(origins) }
        var pOwners by remember(session) {
            mutableStateOf(
                if (single) listOf(session.anchorOwnerOf(safeStart))
                else if (session.anchorOwners.isNotEmpty()) session.anchorOwners
                else List(images.size) { session.ownerId },
            )
        }
        var pIndices by remember(session) {
            mutableStateOf(
                if (single) listOf(session.anchorIndexInOwner(safeStart))
                else if (session.anchorIndices.isNotEmpty()) session.anchorIndices
                else images.indices.toList(),
            )
        }
        var streamLoadedPage by remember(session) { mutableStateOf(stream?.loadedPage ?: 0) }
        var streamLoading by remember(session) { mutableStateOf(false) }
        val streamMaxPage = remember(session) {
            if (stream != null) minOf(stream.totalPage, stream.loadedPage + stream.maxExtraPages) else 0
        }
        val pagerState = rememberPagerState(
            initialPage = if (single) 0 else safeStart,
        ) { pImages.size }

        LaunchedEffect(pagerState.currentPage, pImages.size) {
            scale = 1f
            offset = Offset.Zero
            val cur = pagerState.currentPage.coerceIn(0, (pImages.size - 1).coerceAtLeast(0))
            PreviewMorphController.currentIndex = if (single) safeStart else cur
            PreviewMorphController.currentUrl = pImages.getOrNull(cur).orEmpty()
            PreviewMorphController.currentAnchorOwner = pOwners.getOrNull(cur).orEmpty()
            PreviewMorphController.currentAnchorIndex = pIndices.getOrNull(cur) ?: -1
            for (i in listOf(cur - 1, cur + 1, cur + 2)) {
                val u = pImages.getOrNull(i) ?: continue
                ImageCache.load(u, ImageCache.namespaceOf(original = false, preview = true), previewTargetPx, false)
            }
        }

        // 流式补页（对齐鸿蒙 ImagePreview）：滑到已加载图片末尾（距末尾 ≤2 张）时拉后续楼层页并追加图片；
        // 追加的图片没有已挂载格子锚点 → 关闭时走无飞行淡出降级。
        LaunchedEffect(stream, pagerState.currentPage, pImages.size, streamLoadedPage) {
            if (stream == null || single || streamLoading) return@LaunchedEffect
            val remain = pImages.size - 1 - pagerState.currentPage
            if (remain > 2) return@LaunchedEffect
            if (streamLoadedPage >= streamMaxPage) return@LaunchedEffect
            streamLoading = true
            var pageToLoad = streamLoadedPage + 1
            while (pageToLoad <= streamMaxPage) {
                val res = runCatching {
                    ThreadDetailRepository.shared.fetchThreadDetailCoalesced(
                        tid = stream.tid,
                        page = pageToLoad,
                        sortType = stream.sortType,
                        seeLz = stream.seeLz,
                        forumId = stream.forumId,
                        commentRn = 3,
                    )
                }.getOrNull()
                var added = false
                if (res != null) {
                    val newImgs = res.floors.flatMap { it.images }
                    val newOrigins = res.floors.flatMap { it.imageOrigins }
                    if (newImgs.isNotEmpty()) {
                        pImages = pImages + newImgs
                        pOrigins = pOrigins + List(newImgs.size) { i -> newOrigins.getOrNull(i).orEmpty() }
                        pOwners = pOwners + List(newImgs.size) { "" }
                        pIndices = pIndices + List(newImgs.size) { -1 }
                        added = true
                    }
                }
                streamLoadedPage = pageToLoad
                pageToLoad++
                if (added) break
            }
            streamLoading = false
        }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = bgAlpha }
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = scale <= 1f,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = imageAlpha
                    // 无锚点关闭（流式追加页 / 视口外图）：不做原地闪没，改为向下轻移 + 缩小 + 淡出
                    val noSourceClosing = PreviewMorphController.phase == MorphPhase.Closing &&
                        PreviewMorphController.sourceRect == null
                    if (noSourceClosing) {
                        val f = PreviewMorphController.progress.coerceIn(0f, 1f)
                        val s = 0.88f + 0.12f * f
                        scaleX = s
                        scaleY = s
                        translationY = (1f - f) * size.height * 0.06f
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                        translationY = 0f
                    }
                },
            ) { page ->
                val url = pImages[page]
                val origin = pOrigins.getOrNull(page).orEmpty()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(page) {
                            // 缩放/平移分级消费：
                            // - 双指：缩放 + 平移并消费；
                            // - 单指且已放大（scale > 1）：拖动图片并消费；
                            // - 单指且未放大（scale <= 1）：不消费 → 事件交给 HorizontalPager 左右翻页
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var multiTouch = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    if (pressed.size >= 2) {
                                        multiTouch = true
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val next = (scale * zoomChange).coerceIn(1f, 4f)
                                        scale = next
                                        offset = if (next <= 1f) Offset.Zero else offset + panChange
                                        event.changes.forEach { it.consume() }
                                    } else if (scale > 1f) {
                                        val change = pressed.first()
                                        val delta = change.position - change.previousPosition
                                        if (delta != Offset.Zero) {
                                            offset += delta
                                            change.consume()
                                        }
                                    } else if (multiTouch) {
                                        // 双指缩放回到 1× 后仍有手指按着：吃掉残留移动，避免误触翻页
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        .pointerInput(page) {
                            detectTapGestures(
                                onDoubleTap = {
                                    scale = if (scale > 1f) 1f else 2.5f
                                    if (scale <= 1f) offset = Offset.Zero
                                },
                                onTap = { controlsVisible = !controlsVisible },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    PreviewImage(
                        url = url,
                        originUrl = origin,
                        gridTargetPx = gridTargetPx,
                        previewTargetPx = previewTargetPx,
                        initialBitmap = if (page == pagerState.currentPage) initialBitmap else null,
                        onContentReady = onContentReady,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            }

            // ---- 控件层（顶部页码胶囊 + 底部右侧四圆钮），点击图片显隐 ----
            if (controlsAlphaAnim > 0.01f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = controlsAlphaAnim },
                ) {
                    // 左上页码胶囊（顶距 12）
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 16.dp, top = 12.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(PreviewGlass.fill)
                            .border(0.5.dp, PreviewGlass.line, RoundedCornerShape(26.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            "${pagerState.currentPage + 1} / ${pImages.size}",
                            fontSize = fs(14),
                            color = Color.White,
                        )
                    }

                    // 底部右侧：关闭 / [九宫格] / 收藏 / 保存（48dp 圆钮，间距 12，底距 28）
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PreviewGlassButton(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                                onDismiss()
                            },
                        ) {
                            CloseGlyph("关闭预览")
                        }
                        if (galleryEnabled) {
                            var btnRect by remember { mutableStateOf<Rect?>(null) }
                            PreviewGlassButton(
                                onClick = {
                                    // 先复位缩放：图墙从 1× 态接管；点击瞬间实时矩形作黑块膨胀起点
                                    scale = 1f
                                    offset = Offset.Zero
                                    val r = btnRect
                                    if (r != null) onOpenGallery(r) else onOpenGallery(Rect.Zero)
                                },
                                modifier = Modifier.onGloballyPositioned {
                                    btnRect = it.boundsInWindow()
                                    onGalleryButtonRect(it.boundsInWindow())
                                },
                            ) {
                                GalleryGlyph()
                            }
                        }
                        PreviewGlassButton(
                            onClick = {
                                val url = pImages.getOrNull(pagerState.currentPage) ?: return@PreviewGlassButton
                                val origin = pOrigins.getOrNull(pagerState.currentPage).orEmpty()
                                collect(url, origin)
                            },
                        ) {
                            StarGlyph("收藏图片")
                        }
                        PreviewGlassButton(
                            onClick = {
                                val url = pImages.getOrNull(pagerState.currentPage) ?: return@PreviewGlassButton
                                val origin = pOrigins.getOrNull(pagerState.currentPage).orEmpty()
                                requestSave(url, origin)
                            },
                        ) {
                            if (saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                            } else {
                                SaveGlyph()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 预览/图墙控件深色玻璃（对齐鸿蒙 Theme.glassControlSolid(true) + glassControlLine(true)） */
internal object PreviewGlass {
    val fill = Color(0x33FFFFFF)
    val line = Color(0x59FFFFFF)
    val shadow = Color(0x40000000)
}

@Composable
internal fun PreviewGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // 不再使用 Modifier.shadow：部分系统（ColorOS 等）对 shadow(clip=false) 的渲染会在按钮内画出一块
    // 白色多边形（实测八边形白块），改成自绘柔和暗环 + 半透明白底 + 0.5dp 描边
    Box(
        modifier = modifier
            .size(48.dp)
            .drawBehind {
                drawCircle(
                    color = PreviewGlass.shadow,
                    radius = size.minDimension / 2f + 1.dp.toPx(),
                )
            }
            .clip(CircleShape)
            .background(PreviewGlass.fill)
            .border(0.5.dp, PreviewGlass.line, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 九宫格图标：自绘 2×2 方块（8dp / 圆角 2 / 间距 3） */
@Composable
internal fun GalleryGlyph() {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
        }
    }
}

/** 关闭图标：自绘 X（2dp 圆头描边、22dp，与下载/九宫格同重量） */
@Composable
internal fun CloseGlyph(contentDescription: String) {
    val strokePx = with(LocalDensity.current) { 2.dp.toPx() }
    Canvas(
        Modifier
            .size(22.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.24f)
            lineTo(w * 0.76f, h * 0.76f)
            moveTo(w * 0.76f, h * 0.24f)
            lineTo(w * 0.24f, h * 0.76f)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 收藏图标：自绘五角星（2dp 圆角描边、22dp，与下载/九宫格同重量） */
@Composable
internal fun StarGlyph(contentDescription: String) {
    val strokePx = with(LocalDensity.current) { 2.dp.toPx() }
    Canvas(
        Modifier
            .size(22.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f + h * 0.03f
        val outer = w * 0.44f
        val inner = w * 0.19f
        val path = Path().apply {
            for (i in 0 until 10) {
                val angle = Math.toRadians(-90.0 + i * 36.0)
                val r = if (i % 2 == 0) outer else inner
                val x = cx + (r * cos(angle)).toFloat()
                val y = cy + (r * sin(angle)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 保存图标：自绘「下载箭头 + 托盘」（2dp 圆头描边，与其它线性图标同风格） */
@Composable
internal fun SaveGlyph() {
    val strokePx = with(LocalDensity.current) { 2.dp.toPx() }
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val path = Path().apply {
            // 箭杆
            moveTo(cx, h * 0.14f)
            lineTo(cx, h * 0.62f)
            // 箭头
            moveTo(cx - w * 0.22f, h * 0.42f)
            lineTo(cx, h * 0.64f)
            lineTo(cx + w * 0.22f, h * 0.42f)
            // 托盘（U 形）
            moveTo(w * 0.18f, h * 0.58f)
            lineTo(w * 0.18f, h * 0.84f)
            lineTo(w * 0.82f, h * 0.84f)
            lineTo(w * 0.82f, h * 0.58f)
        }
        drawPath(
            path = path,
            color = Color.White,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 预览/图墙期间隐藏状态栏（保留导航），退出恢复原状；多层叠加时引用计数，最后一层退出才恢复 */
internal object PreviewBarGuard {
    var count: Int = 0
        private set
    private var controller: WindowInsetsControllerCompat? = null
    private var prevLight: Boolean? = null

    fun attach(c: WindowInsetsControllerCompat, light: Boolean?) {
        // 仅第一层记录进入前的图标明暗：嵌套层（图片墙→预览）进入时状态栏已隐藏且图标已被置反，
        // 若覆盖 prevLight，恢复后状态栏图标明暗会错乱
        if (count == 0) prevLight = light
        controller = c
    }

    fun acquire() {
        count++
    }

    /** 返回 true 表示当前已是最后一层（调用方负责恢复） */
    fun release(): Boolean {
        count = (count - 1).coerceAtLeast(0)
        return count == 0
    }

    /** 只剩最后一层时提前恢复状态栏（退出动画结束、撤黑底之前调用，避免与黑底消失同帧造成跳动） */
    fun restoreIfLast() {
        if (count <= 1) restoreNow()
    }

    fun restoreNow() {
        val c = controller ?: return
        // 显示态必须先复位行为标志（非瞬态），否则 show() 被系统当临时唤出、几秒后自动缩回
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        // C：无条件恢复 systemBars（原按 DetailStatusBar.visible 分支只 show navigationBars → 一旦 visible
        // 被误记为 false 状态栏永久隐藏）。全 App 唯一 hide(statusBars()) 就在 PreviewSystemBars，
        // 进入前状态栏必为可见，无需"保持隐藏"分支；导航栏本就未隐藏，多 show 一次幂等无害。
        c.show(WindowInsetsCompat.Type.systemBars())
        prevLight?.let { c.isAppearanceLightStatusBars = it }
        // A3：恢复后清空 prevLight，下次进入由 attach() 在 count==0 时重新记录
        prevLight = null
        // A2：恢复即复位意图位，避免进程级脏值残留到下一次恢复
        DetailStatusBar.visible = true
    }
}

@Composable
internal fun PreviewSystemBars(hide: Boolean) {
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(hide) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        if (hide && controller != null) {
            PreviewBarGuard.attach(controller, controller.isAppearanceLightStatusBars)
            PreviewBarGuard.acquire()
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
            controller.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (hide && controller != null && PreviewBarGuard.release()) {
                PreviewBarGuard.restoreNow()
            }
        }
    }
}

/** 位图像素面积（换源「只升不降」判据） */
private fun areaOf(b: Bitmap?): Long = b?.let { it.width.toLong() * it.height.toLong() } ?: 0L

/** 取分辨率最大的一张（缓存多档并存时用） */
private fun pickLargest(vararg candidates: Bitmap?): Bitmap? =
    candidates.filterNotNull().maxByOrNull { areaOf(it) }

/** 预览单图：双层交接（底层永不换 src，顶层仅在更高分辨率时淡入） */
@Composable
private fun PreviewImage(
    url: String,
    originUrl: String,
    gridTargetPx: Int,
    previewTargetPx: Int,
    initialBitmap: Bitmap? = null,
    onContentReady: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = TpTheme.colors
    val gNs = ImageCache.namespaceOf(original = false, preview = false)
    val pvNs = ImageCache.namespaceOf(original = false, preview = true)
    val oNs = ImageCache.namespaceOf(original = true, preview = false)

    // 底层：morph 交接帧优先（保证交接逐像素一致）；否则按分辨率降序取缓存（原图 > 720 > 网格档）
    var base by remember(url, originUrl) {
        mutableStateOf<Bitmap?>(
            initialBitmap ?: pickLargest(
                originUrl.takeIf { it.isNotEmpty() }?.let { ImageCache.cached(it, oNs, 0) },
                ImageCache.cached(url, pvNs, previewTargetPx),
                ImageCache.cached(url, gNs, gridTargetPx),
                ImageCache.cached(url, gNs, 0),
            ),
        )
    }
    var top by remember(url, originUrl) { mutableStateOf<Bitmap?>(null) }
    var showTop by remember(url, originUrl) { mutableStateOf(false) }
    var failed by remember(url, originUrl) { mutableStateOf(false) }

    LaunchedEffect(url, originUrl) {
        // 预览清晰度修复：不限于 720 档。
        // - 有 originUrl（原图）就加载原图；
        // - 没有 originUrl 时加载 url 的**原生全分辨率**（targetWidth=0，不再把 960 的 big_pic 压成 720）；
        // - 720 只作为极低档缩略图兜底，不再作为首页预览的天花板。
        val fullUrl = originUrl.ifEmpty { url }
        val fullJob = async {
            runCatching { ImageCache.load(fullUrl, oNs, 0, false) }.getOrNull()
        }
        if (base == null) {
            val g = runCatching { ImageCache.load(url, gNs, gridTargetPx, false) }.getOrNull()
            var pv: Bitmap? = null
            if (g == null) {
                pv = runCatching { ImageCache.load(url, pvNs, previewTargetPx, false) }.getOrNull()
            }
            base = pickLargest(g, pv)
        }
        if (base == null) {
            val full = fullJob.await()
            if (full != null) {
                base = full
            } else {
                val pv = runCatching { ImageCache.load(url, pvNs, previewTargetPx, false) }.getOrNull()
                if (pv != null) base = pv
            }
            if (base == null) {
                failed = true
                onContentReady()
                return@LaunchedEffect
            }
        }
        onContentReady()
        // 升级必须等 morph 交接完成（Visible）后再开始展示，避免交接帧分辨率突变造成「闪一下」；
        // 但最高档的下载已经并行启动，不等动画结束才开始。
        snapshotFlow { PreviewMorphController.phase }
            .first { it == MorphPhase.Visible || it == MorphPhase.Idle }
        delay(120)
        // 顶层换源「只升不降」：新图不比当前显示层更大就不覆盖（鸿蒙同款经验，否则会出现
        // 「先清晰后变糊」——低档位 top 淡入盖掉更清晰的底层）。
        suspend fun upgrade(b: Bitmap?) {
            if (b == null) return
            val curBest = maxOf(areaOf(base), areaOf(top))
            if (areaOf(b) <= curBest) return
            top = b
            delay(60)
            showTop = true
        }
        val full = fullJob.await()
        upgrade(full)
        if (full == null) {
            upgrade(runCatching { ImageCache.load(url, pvNs, previewTargetPx, false) }.getOrNull())
        }
    }

    val topAlpha by animateFloatAsState(
        targetValue = if (showTop && top != null) 1f else 0f,
        animationSpec = tween(120),
        label = "previewTopLayerAlpha",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val b = base
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        val t = top
        if (t != null) {
            Image(
                bitmap = t.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = topAlpha },
            )
        }
        if (b == null && !failed) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.dp,
                color = Color.White,
            )
        }
        if (failed) {
            Text("加载失败", fontSize = fs(13), color = colors.textTertiary)
        }
    }
}
