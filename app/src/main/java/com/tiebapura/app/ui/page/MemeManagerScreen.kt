package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.model.LocalMemeItem
import com.tiebapura.app.data.repository.LocalMemeStore
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable
import kotlin.math.roundToInt

private const val MEME_GRID_COLUMNS = 3
private val MEME_CELL_HEIGHT = 120.dp
private val MEME_GRID_GAP = 6.dp
private val MEME_CELL_SHAPE = RoundedCornerShape(16.dp)

/**
 * 本地表情管理页（F-159 / F-182，对齐鸿蒙 `MemeManager.ets`）：
 * - 3 列大图宫格（格高 120 / gap 6 / 圆角 16）；
 * - 顶栏 返回 + 「表情管理」+ 编辑/完成（有数据时显示）；
 * - 编辑态：点表情勾选（22 圆勾角标），底部悬浮条 全选/取消全选 + 移除（N）（无确认，直接批量移除）；
 * - 非编辑态：长按 350ms 拖拽排序（拖起快照原始槽位 + 累计位移目标位，松手 splice 取出插入 → 落盘）；
 * - 返回键：编辑态先退编辑，再退出页面。
 */
@Composable
fun MemeManagerScreen(onBack: () -> Unit) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    var items by remember { mutableStateOf<List<LocalMemeItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var editMode by remember { mutableStateOf(false) }
    var selectedUrls by remember { mutableStateOf<Set<String>>(emptySet()) }

    // 拖拽状态：拖起项 / 原始槽位 / 目标槽位 / 指针当前窗口坐标
    var draggingUrl by remember { mutableStateOf<String?>(null) }
    var draggingItem by remember { mutableStateOf<LocalMemeItem?>(null) }
    var dragFromIndex by remember { mutableIntStateOf(-1) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    var dragPoint by remember { mutableStateOf(Offset.Zero) }
    val cellBounds = remember { HashMap<String, Rect>() }

    val listState = rememberLazyGridState()
    val progress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 80f).coerceIn(0f, 1f)
        }
    }

    // 长按 350ms 进入拖拽（Compose 默认长按时长较长，用局部 ViewConfiguration 覆盖）
    val baseVc = LocalViewConfiguration.current
    val dragVc = remember(baseVc) {
        object : ViewConfiguration by baseVc {
            override val longPressTimeoutMillis: Long get() = 350L
        }
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun exitEdit() {
        editMode = false
        selectedUrls = emptySet()
    }

    LaunchedEffect(Unit) {
        items = runCatching { LocalMemeStore.load() }.getOrDefault(emptyList())
        loading = false
    }

    fun toggleSelect(url: String) {
        selectedUrls = if (url in selectedUrls) selectedUrls - url else selectedUrls + url
    }

    fun isAllSelected(): Boolean = items.isNotEmpty() && selectedUrls.size == items.size

    fun toggleSelectAll() {
        selectedUrls = if (isAllSelected()) emptySet() else items.map { it.url }.toSet()
    }

    fun removeSelected() {
        val urls = selectedUrls
        if (urls.isEmpty()) return
        val count = urls.size
        runCatching { LocalMemeStore.removeBatch(urls) }.onSuccess { next ->
            items = next
            selectedUrls = emptySet()
            editMode = false
            toast("已移除 $count 个表情")
        }.onFailure {
            toast("移除失败，请重试")
        }
    }

    fun nearestTargetIndex(point: Offset, fallback: Int): Int {
        for ((url, rect) in cellBounds) {
            if (rect.contains(point)) {
                val idx = items.indexOfFirst { it.url == url }
                if (idx >= 0) return idx
            }
        }
        var bestUrl: String? = null
        var bestDist = Float.MAX_VALUE
        for ((url, rect) in cellBounds) {
            val c = rect.center
            val dx = c.x - point.x
            val dy = c.y - point.y
            val d = dx * dx + dy * dy
            if (d < bestDist) {
                bestDist = d
                bestUrl = url
            }
        }
        val idx = if (bestUrl != null) items.indexOfFirst { it.url == bestUrl } else -1
        return if (idx >= 0) idx else fallback
    }

    fun startDrag(index: Int, item: LocalMemeItem, local: Offset) {
        val b = cellBounds[item.url] ?: return
        draggingItem = item
        draggingUrl = item.url
        dragFromIndex = index
        dragTargetIndex = index
        dragPoint = b.topLeft + local
    }

    fun moveDrag(delta: Offset) {
        if (draggingUrl == null) return
        val next = dragPoint + delta
        dragPoint = next
        val target = nearestTargetIndex(next, dragTargetIndex)
        if (target >= 0 && target != dragTargetIndex) dragTargetIndex = target
    }

    fun finishDrag(commit: Boolean) {
        val from = dragFromIndex
        val to = dragTargetIndex
        val url = draggingUrl
        draggingUrl = null
        draggingItem = null
        dragFromIndex = -1
        dragTargetIndex = -1
        if (!commit || url == null || from < 0 || to < 0 || from == to) return
        if (from >= items.size || to >= items.size) return
        val next = items.toMutableList()
        val moved = next.removeAt(from)
        next.add(to.coerceIn(0, next.size), moved)
        items = next
        runCatching { LocalMemeStore.reorder(next) }.onFailure {
            toast("保存失败，请重试")
            items = runCatching { LocalMemeStore.load() }.getOrDefault(items)
        }
    }

    BackHandler(enabled = true) {
        if (editMode) exitEdit() else onBack()
    }

    CompositionLocalProvider(LocalViewConfiguration provides dragVc) {
        Box(Modifier.fillMaxSize().background(colors.bg)) {
            PageShell(
                progress = progress,
                background = colors.bg,
                bottomBarHeight = 0.dp,
                bottomBarGap = 0.dp,
                topBar = { p, bd, materialHeight ->
                    TpTopBar(
                        progress = p,
                        backdrop = bd,
                        materialHeight = materialHeight,
                        title = "表情管理",
                        leadingIcon = TpIcons.Back,
                        onLeading = { if (editMode) exitEdit() else onBack() },
                        trailingText = if (items.isNotEmpty()) (if (editMode) "完成" else "编辑") else null,
                        onTrailingText = {
                            if (editMode) {
                                exitEdit()
                            } else {
                                editMode = true
                                selectedUrls = emptySet()
                            }
                        },
                    )
                },
            ) { padding ->
                val topPad = padding.calculateTopPadding()
                val bottomPad = padding.calculateBottomPadding()
                when {
                    loading -> Box(
                        Modifier.fillMaxSize().padding(top = topPad),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.dp,
                            color = colors.brand,
                        )
                    }
                    items.isEmpty() -> Box(
                        Modifier.fillMaxSize().padding(top = topPad),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier.height(240.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("还没有本地收藏的表情", fontSize = fs(14), color = colors.textSecondary)
                            Spacer(Modifier.height(6.dp))
                            Text("在帖子里长按表情即可收藏到本地", fontSize = fs(12), color = colors.textTertiary)
                        }
                    }
                    else -> LazyVerticalGrid(
                        state = listState,
                        columns = GridCells.Fixed(MEME_GRID_COLUMNS),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top = topPad + Spacing.xs,
                            bottom = bottomPad + if (editMode) 76.dp else Spacing.xl,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(MEME_GRID_GAP),
                        verticalArrangement = Arrangement.spacedBy(MEME_GRID_GAP),
                    ) {
                        items(
                            count = items.size,
                            key = { idx -> "mgr_${items[idx].url}" },
                        ) { idx ->
                            val item = items[idx]
                            val isDragged = draggingUrl == item.url
                            val isTarget = draggingUrl != null && idx == dragTargetIndex && idx != dragFromIndex
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(MEME_CELL_HEIGHT)
                                    .clip(MEME_CELL_SHAPE)
                                    .background(colors.bgSurface)
                                    .onGloballyPositioned { coords ->
                                        cellBounds[item.url] = coords.boundsInWindow()
                                    }
                                    .then(
                                        if (isTarget) {
                                            Modifier.border(2.dp, colors.brand, MEME_CELL_SHAPE)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .then(
                                        if (editMode) {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { toggleSelect(item.url) }
                                        } else {
                                            Modifier.pointerInput(item.url, idx) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { local -> startDrag(idx, item, local) },
                                                    onDragEnd = { finishDrag(true) },
                                                    onDragCancel = { finishDrag(false) },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        moveDrag(dragAmount)
                                                    },
                                                )
                                            }
                                        },
                                    )
                                    .alpha(if (isDragged) 0.35f else 1f),
                            ) {
                                TpAsyncImage(
                                    url = item.thumb.ifEmpty { item.url },
                                    contentDescription = null,
                                    targetWidth = MEME_CELL_HEIGHT,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (editMode) {
                                    val selected = item.url in selectedUrls
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) colors.brand else Color(0x66000000))
                                            .border(1.5.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(
                                                TpIcons.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 拖拽浮层：跟随指针（窗口坐标），半透明 120 格预览
            val dragItem = draggingItem
            if (dragItem != null) {
                val halfPx = with(density) { (MEME_CELL_HEIGHT / 2).toPx() }
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (dragPoint.x - halfPx).roundToInt(),
                                (dragPoint.y - halfPx).roundToInt(),
                            )
                        }
                        .size(MEME_CELL_HEIGHT)
                        .graphicsLayer {
                            alpha = 0.9f
                            scaleX = 1.04f
                            scaleY = 1.04f
                            shadowElevation = 16f
                            shape = MEME_CELL_SHAPE
                            clip = true
                        }
                        .background(colors.bgElevated),
                ) {
                    TpAsyncImage(
                        url = dragItem.thumb.ifEmpty { dragItem.url },
                        contentDescription = null,
                        targetWidth = MEME_CELL_HEIGHT,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // 编辑态底部悬浮操作条
            if (editMode) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.bgCard)
                            .border(0.5.dp, colors.divider, RoundedCornerShape(20.dp))
                            .tpClickable(RoundedCornerShape(20.dp)) { toggleSelectAll() }
                            .padding(horizontal = Spacing.lg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (isAllSelected()) "取消全选" else "全选",
                            fontSize = fs(14),
                            color = colors.textPrimary,
                        )
                    }
                    val hasSel = selectedUrls.isNotEmpty()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (hasSel) colors.danger else colors.bgSurface)
                            .then(
                                if (hasSel) {
                                    Modifier.tpClickable(RoundedCornerShape(20.dp)) { removeSelected() }
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "移除（${selectedUrls.size}）",
                            fontSize = fs(14),
                            fontWeight = FontWeight.Medium,
                            color = if (hasSel) Color.White else colors.textTertiary,
                        )
                    }
                }
            }
        }
    }
}
