package com.tiebapura.app.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.repository.HomeThread
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable
import com.tiebapura.app.ui.theme.tpClickableCard

/**
 * 列表卡某张图片**实际显示**的 URL（预取与显示必须同源，否则缓存 key 对不上会白下一份）：
 * 单图通栏用大图；多图宫格缩略档优先、缺省回退大图。
 */
internal fun cardDisplayImageUrl(thread: HomeThread, index: Int): String {
    if (thread.images.size <= 1) return thread.images.getOrNull(index).orEmpty()
    return thread.imageThumbs.getOrNull(index)?.takeIf { it.isNotEmpty() }
        ?: thread.images.getOrNull(index).orEmpty()
}

/**
 * 卡片图片列表的持续预取（首页推荐/关注、吧主页、精选、吧内搜索共用）：
 * - 首屏可见卡：按序立刻预取（前 2 卡同时发，其余每卡错 20ms，让第一张先出）；
 * - 滚动中：持续预取「下一屏」（可见区之后约 [PREFETCH_LOOKAHEAD_ITEMS] 项），
 *   不等停手；预取是共享在途的低优先级任务，卡片挂载会直接复用同一请求；
 * - 缩略档 360 约 35KB/张，提前一屏约多下 300~500KB，换来滑入当帧出图。
 */
@Composable
internal fun CardListImagePrefetcher(
    gridState: LazyStaggeredGridState,
    threads: () -> List<HomeThread>,
    cardWidthDp: Int,
    /** 线程列表变化键（分页追加后重启预取窗口）；默认按列表长度 */
    listKey: Any? = null,
    /** 网格首项到帖子首项的偏移（吧主页有吧头/置顶卡，需传入） */
    indexOffset: Int = 0,
) {
    val density = LocalDensity.current
    val gridWidthPx = with(density) {
        (((cardWidthDp - 32 - 12) / 3).coerceAtLeast(16)).dp.roundToPx()
    }
    val singleWidthPx = with(density) { cardWidthDp.dp.roundToPx() }
    val avatarWidthPx = with(density) { 36.dp.roundToPx() }

    fun prefetchThread(t: HomeThread) {
        val n = minOf(t.images.size, 3)
        for (idx in 0 until n) {
            val url = cardDisplayImageUrl(t, idx)
            if (url.isEmpty()) continue
            ImageCache.prefetch(
                url = url,
                targetWidthPx = if (t.images.size == 1) singleWidthPx else gridWidthPx,
            )
        }
        if (t.authorAvatar.isNotEmpty()) {
            ImageCache.prefetch(t.authorAvatar, targetWidthPx = avatarWidthPx, allowPlaceholder = true)
        }
    }

    val key = listKey ?: threads().size
    LaunchedEffect(gridState, key, indexOffset) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.firstOrNull()?.index ?: -1) to
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1)
        }
            .distinctUntilChanged()
            .collect { (firstGrid, lastGrid) ->
                if (firstGrid < 0 || lastGrid < 0) return@collect
                val items = threads()
                if (items.isEmpty()) return@collect
                val first = (firstGrid - indexOffset).coerceAtLeast(0)
                val last = (lastGrid - indexOffset).coerceAtLeast(0)
                val end = minOf(last + PREFETCH_LOOKAHEAD_ITEMS, items.size - 1)
                for (i in first..end) {
                    val t = items.getOrNull(i) ?: continue
                    prefetchThread(t)
                    // 首屏前两卡立刻发，其余轻微错峰，避免一拥而上占满图片通道
                    if (i - first >= 2) kotlinx.coroutines.delay(10)
                }
            }
    }
}

/** 预取窗口向后多看几项（约一屏；多列档也足够盖住下一次滑动） */
internal const val PREFETCH_LOOKAHEAD_ITEMS = 6

/** F-067 按下预取：按下后 60ms 未抬起且位移 ≤12dp → 触发预取；移动超限/提前抬起 → 取消 */
private fun Modifier.pressPrefetch(onPrefetch: (() -> Unit)?): Modifier {
    if (onPrefetch == null) return this
    return this.pointerInput(onPrefetch) {
        val slop = 12.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // 超时返回 null = 60ms 内未取消 → 触发；返回 true = 移动超限/提前抬起 → 取消
            val cancelled = withTimeoutOrNull(60) {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) return@withTimeoutOrNull true
                    if ((change.position - down.position).getDistance() > slop) return@withTimeoutOrNull true
                }
                true
            }
            if (cancelled == null) onPrefetch()
        }
    }
}

/**
 * 首页/吧主页帖子卡（对齐鸿蒙 `CommonComponents.ThreadCard` 的结构）。
 *
 * 结构：头像 + 昵称 + 吧名 + 时间 → 标题（≤2 行）→ 摘要（≤2 行）→ 图片（单图 / 3 列宫格）
 * → 操作胶囊（回复数 / 点赞数）。
 *
 * 紧凑档（卡宽 < 240dp 时鸿蒙会切 30/15 胶囊）：本片按 [compact] 参数显式控制，
 * 宽度自适应放到 M6 形态适配统一处理。
 */
@Composable
fun ThreadCard(
    thread: HomeThread,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /**
     * 卡片实际宽度（dp）；`0` = 未知，回退到默认档。
     *
     * 用来算**图片下载档位**：CDN 的 `w%3D` 参数可用（实测有效），
     * 3 列档下卡只有 ~100dp，却下载 960 图是纯浪费（158KB vs 35KB）。
     */
    cardWidthDp: Int = 0,
    /** 列表正在滚动时传 true：大图暂停请求，停稳后才下载 */
    scrollPaused: Boolean = false,
    onClick: () -> Unit = {},
    onShare: () -> Unit = {},
    onComment: () -> Unit = {},
    onLike: () -> Unit = {},
    /** F-067 按下预取：按下 60ms 且位移 ≤12dp 时触发（位移超限/提前抬起取消） */
    onPressPrefetch: (() -> Unit)? = null,
    /** 图片直开预览（对齐鸿蒙 FeedImagePreviewHost）：注入后图片区独立命中，不冒泡进帖子详情 */
    onImageTap: ((index: Int) -> Unit)? = null,
    /** morph 锚点作用域（同一 tid 可能同时存在于多个常驻列表/档位，需隔离避免互相覆盖） */
    morphScope: String = "",
) {
    val colors = TpTheme.colors
    // 卡内 padding 16×2、宫格 gap 6×2 → 单格宽 = (卡宽 - 44) / 3
    val gridTargetWidth = if (cardWidthDp > 0) {
        (((cardWidthDp - 32 - 12) / 3).coerceAtLeast(16)).dp
    } else {
        110.dp
    }
    val singleTargetWidth = if (cardWidthDp > 0) cardWidthDp.dp else 300.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressPrefetch(onPressPrefetch)
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .tpClickableCard {
                // 快速轻点（<60ms）按下预取会被取消：点击时补一次预取兜底（内存/在途去重，不重复请求）
                onPressPrefetch?.invoke()
                onClick()
            }
            .padding(Spacing.lg),
    ) {
        // 头：头像 + 昵称 + 吧名 + 时间
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    // 中性骨架底：加载中/失败/无头像三态统一，避免头像落地前露出品牌蓝圆盘
                    .background(colors.skeletonBase),
                contentAlignment = Alignment.Center,
            ) {
                if (thread.authorAvatar.isNotEmpty()) {
                    TpAsyncImage(
                        url = thread.authorAvatar,
                        contentDescription = thread.authorName,
                        targetWidth = 36.dp,
                        allowPlaceholder = true,
                        modifier = Modifier.fillMaxSize(),
                        fallback = { AvatarPlaceholder(36.dp) },
                    )
                } else {
                    AvatarPlaceholder(36.dp)
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                if (com.tiebapura.app.data.repository.ProfileRepository.isPlaceholderName(thread.authorName)) {
                    if (thread.authorAvatar.isEmpty()) {
                        // 校准中（头像也没拿到）：骨架条
                        Box(
                            modifier = Modifier
                                .width(88.dp)
                                .height(13.dp)
                                .background(colors.skeletonBase, RoundedCornerShape(6.dp)),
                        )
                    } else {
                        // 校准已完成但服务端资料本身无真名（部分账号事实如此，上轮验收确认）：
                        // 显示中性「吧友」占位，不再挂误导性的骨架条
                        Text(
                            "吧友",
                            fontSize = fs(13),
                            fontWeight = FontWeight.Medium,
                            color = colors.textTertiary,
                        )
                    }
                } else {
                    Text(
                        thread.authorName,
                        fontSize = fs(13),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (thread.forumName.isNotEmpty()) {
                    Text(
                        thread.forumName,
                        fontSize = fs(11),
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (thread.createTime.isNotEmpty()) {
                Text(thread.createTime, fontSize = fs(11), color = colors.textTertiary)
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        // 标题
        Row(verticalAlignment = Alignment.Top) {
            if (thread.isTop) {
                Text("置顶", fontSize = fs(10), color = colors.badgePin, modifier = Modifier.padding(top = 3.dp))
                Spacer(Modifier.width(6.dp))
            }
            if (thread.isGood) {
                Text("精", fontSize = fs(10), color = colors.success, modifier = Modifier.padding(top = 3.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                thread.title,
                fontSize = fs(16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (thread.abstractText.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                thread.abstractText,
                fontSize = fs(13),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 图片：1 张通栏；2~3 张宫格；>3 张末格显示 +N
        // 不再「整卡等齐再揭示」：每张命中即出图（缓存/预取）或下载完成即出图，格子尺寸固定不跳版。
        if (thread.images.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            val ownerId = if (morphScope.isEmpty()) thread.tid.toString() else "$morphScope:${thread.tid}"
            if (thread.images.size == 1) {
                val shape = RoundedCornerShape(Radius.grid)
                val key0 = PreviewMorphController.anchorKey(MorphHost.FEED, ownerId, 0)
                val rectHolder = remember { arrayOfNulls<Rect>(1) }
                val bmpHolder = remember { arrayOfNulls<Bitmap>(1) }
                if (onImageTap != null) {
                    DisposableEffect(key0) { onDispose { PreviewMorphController.clearAnchor(key0) } }
                }
                TpAsyncImage(
                    url = thread.images[0],
                    contentDescription = null,
                    targetWidth = singleTargetWidth,
                    paused = scrollPaused,
                    onStateChange = if (onImageTap != null) {
                        { st ->
                            if (st is ImgState.Ready) {
                                bmpHolder[0] = st.bitmap
                                rectHolder[0]?.let { PreviewMorphController.reportAnchor(key0, it, bmpHolder[0]) }
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(shape)
                        .background(colors.skeletonBase)
                        .then(
                            if (onImageTap != null) {
                                Modifier
                                    .onGloballyPositioned { coords ->
                                        val r = coords.boundsInWindow()
                                        rectHolder[0] = r
                                        PreviewMorphController.reportAnchor(key0, r, bmpHolder[0])
                                    }
                                    .tpClickable(shape) { onImageTap.invoke(0) }
                            } else Modifier,
                        ),
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    thread.images.take(3).forEachIndexed { index, url ->
                        // **缩略档优先**：宫格格子只有 30~105dp，下载 960 大图纯属浪费
                        // （一屏 36 张 = 3~5MB）。`imageThumbs` 是协议自带的小图，
                        // 不需要改 w/q 参数（那是签名的一部分）。无缩略档才回退大图。
                        val displayUrl = cardDisplayImageUrl(thread, index)
                        val cellShape = RoundedCornerShape(Radius.grid)
                        val cellKey = PreviewMorphController.anchorKey(MorphHost.FEED, ownerId, index)
                        val rectHolder = remember(index) { arrayOfNulls<Rect>(1) }
                        val bmpHolder = remember(index) { arrayOfNulls<Bitmap>(1) }
                        if (onImageTap != null) {
                            DisposableEffect(cellKey) { onDispose { PreviewMorphController.clearAnchor(cellKey) } }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(120.dp)
                                .clip(cellShape)
                                .background(colors.skeletonBase)
                                .then(
                                    if (onImageTap != null) {
                                        Modifier
                                            .onGloballyPositioned { coords ->
                                                val r = coords.boundsInWindow()
                                                rectHolder[0] = r
                                                PreviewMorphController.reportAnchor(cellKey, r, bmpHolder[0])
                                            }
                                            .tpClickable(cellShape) { onImageTap.invoke(index) }
                                    } else Modifier,
                                ),
                        ) {
                            TpAsyncImage(
                                url = displayUrl,
                                contentDescription = null,
                                // 宫格格子实宽 = (卡宽 - 44) / 3；CDN 按这个宽度取档（240/360）
                                targetWidth = gridTargetWidth,
                                // 每张命中即出图：不再错峰、不再整卡等齐
                                onStateChange = { st ->
                                    if (st is ImgState.Ready) {
                                        if (onImageTap != null) {
                                            bmpHolder[0] = st.bitmap
                                            rectHolder[0]?.let {
                                                PreviewMorphController.reportAnchor(cellKey, it, bmpHolder[0])
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            val rest = thread.images.size - 3
                            if (index == 2 && rest > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0x99000000)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("+$rest", fontSize = fs(18), fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        // 操作栏：分享 / 评论 / 点赞，三枚等分胶囊（对齐鸿蒙 layoutWeight(1)）
        Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
            ActionPill(
                icon = TpIcons.Share,
                text = "分享",
                compact = compact,
                modifier = Modifier.weight(1f),
            ) { onShare() }
            ActionPill(
                icon = TpIcons.Comment,
                text = countText(thread.replyNum),
                compact = compact,
                modifier = Modifier.weight(1f),
            ) { onComment() }
            ActionPill(
                icon = TpIcons.Heart,
                text = countText(thread.likeCount),
                compact = compact,
                active = thread.isLiked,
                modifier = Modifier.weight(1f),
            ) { onLike() }
        }
    }
}

/** 操作胶囊：图标 + 文字，等分宽度，高 36 / compact 30，圆角 = 高/2 */
@Composable
private fun ActionPill(
    icon: ImageVector,
    text: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    val h = if (compact) 30.dp else 36.dp
    Row(
        modifier = modifier
            .height(h)
            .background(colors.bgSurface, RoundedCornerShape(h / 2))
            .tpClickable(RoundedCornerShape(h / 2)) { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colors.brand else colors.textSecondary,
            modifier = Modifier.size(if (compact) 15.dp else 18.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text,
            fontSize = fs(if (compact) 11 else 13),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

/** 计数展示：≥1 万转「1.2万」（对齐鸿蒙 `countText`） */
private fun countText(n: Int): String =
    if (n >= 10_000) String.format(java.util.Locale.CHINA, "%.1f万", n / 10_000f) else n.toString()
