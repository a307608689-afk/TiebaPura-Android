package com.tiebapura.app.ui.component

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.tiebapura.app.data.model.LocalMemeItem
import com.tiebapura.app.data.repository.LocalMemeStore
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable
import com.tiebapura.app.ui.theme.tpCombinedClickable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 全部图片墙（F-110，页内覆盖层，对齐鸿蒙 ThreadDetail.GalleryWall）：
 * - 纯黑底由「黑块」承担：入场从触发件实时矩形 240ms EaseOut 膨胀到全屏（圆角 16→0）；
 *   退场不做几何飞行/黑块收缩：整层 260ms EaseIn 淡出 + 内容轻下沉 0→24dp，露出下方静止的详情页；
 * - 内容层入场错帧：延后至黑块膨胀到 35%、180ms EaseOut 淡入 + 上浮 8→0；
 * - 进场/退场期间整屏点击屏障；
 * - 沉浸顶栏：88 黑色渐显带 + 44 返回圆钮 + 「全部图片 · N 张」；多选态顶栏 取消 / 已选 N 张 / 全选；
 * - 网格：gap 6、格子圆角 18、列数按断点（<600→3 / <840→4 / <1440→5 / ≥1440→6）、顶部 98 占位、底部安全区 + 30；
 * - 多选角标 22 圆（选中品牌蓝 + 白勾 / 未选 #59000000 + 2vp 白圈），长按进多选并选中；
 * - 打开期间隐藏状态栏（保留导航），退出恢复。
 */
@Composable
fun GalleryWall(
    images: List<String>,
    origins: List<String>,
    originRect: PreviewRect?,
    onEnterDone: () -> Unit = {},
    onDismiss: () -> Unit,
    onOpenPreview: (index: Int) -> Unit,
) {
    val context = LocalContext.current
    val colors = TpTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val winW = with(density) { config.screenWidthDp.dp.toPx() }
    val winH = with(density) { config.screenHeightDp.dp.toPx() }
    val cols = when {
        config.screenWidthDp < 600 -> 3
        config.screenWidthDp < 840 -> 4
        config.screenWidthDp < 1440 -> 5
        else -> 6
    }

    PreviewSystemBars(hide = true)

    val blockAnim = remember { Animatable(0f) }
    val contentAnim = remember { Animatable(0f) }
    val exitAnim = remember { Animatable(0f) }
    var exiting by remember { mutableStateOf(false) }
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var pendingSave by remember { mutableStateOf<Set<Int>?>(null) }

    // 入场起点矩形：触发件实测；宽扁条先收成 200dp 宽；无矩形用屏幕中心 160 方块（入场专用，退场不做几何飞行）
    val startRect = remember(originRect, winW, winH) {
        val base = originRect ?: PreviewRect(winW / 2f - 80f, winH / 2f - 80f, 160f, 160f)
        if (base.width > with(density) { 200.dp.toPx() }) {
            val w = with(density) { 200.dp.toPx() }
            base.copy(left = base.left + (base.width - w) / 2f, width = w)
        } else base
    }
    val endRect = PreviewRect(0f, 0f, winW, winH)

    LaunchedEffect(Unit) {
        blockAnim.snapTo(0f)
        contentAnim.snapTo(0f)
        delay(16)
        coroutineScope {
            launch {
                blockAnim.animateTo(1f, tween(240, easing = LinearOutSlowInEasing))
                onEnterDone()
            }
            launch {
                // 内容在黑块膨胀到 35% 后再淡入：内容只会「被黑块撑开露出」，不会提前浮在详情页上
                snapshotFlow { blockAnim.value }.first { it >= 0.35f }
                contentAnim.animateTo(1f, tween(180, easing = LinearOutSlowInEasing))
            }
        }
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun requestClose() {
        if (exiting) return
        exiting = true
        selectMode = false
        selected = emptySet()
        // 退场：纯淡出 + 内容轻微下沉（不做几何飞行、无落点黑块收缩）——黑底整层淡出直接露出下方静止的详情页
        PreviewBarGuard.restoreIfLast()
        scope.launch {
            exitAnim.animateTo(1f, tween(260, easing = FastOutLinearInEasing))
            onDismiss()
        }
    }

    suspend fun saveSelected(indices: Set<Int>) {
        busy = true
        var ok = 0
        for (i in indices) {
            val url = images.getOrNull(i) ?: continue
            val origin = origins.getOrNull(i).orEmpty()
            if (ImageSaver.save(context, url, origin).isSuccess) ok++
        }
        busy = false
        toast(if (ok == indices.size) "已保存 $ok 张到相册" else "成功 $ok/${indices.size} 张")
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val pending = pendingSave
        pendingSave = null
        if (granted && pending != null) scope.launch { saveSelected(pending) }
        else if (!granted) toast("需要存储权限才能保存图片")
    }

    fun requestSave(indices: Set<Int>) {
        if (indices.isEmpty()) {
            toast("请先选择图片")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingSave = indices
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        scope.launch { saveSelected(indices) }
    }

    fun collectSelected(indices: Set<Int>) {
        if (indices.isEmpty()) {
            toast("请先选择图片")
            return
        }
        var ok = 0
        for (i in indices) {
            val url = images.getOrNull(i) ?: continue
            val origin = origins.getOrNull(i).orEmpty()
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
            }.onSuccess { ok++ }
        }
        toast("已收藏 $ok 张到本地")
    }

    BackHandler(enabled = true) {
        if (selectMode) {
            selectMode = false
            selected = emptySet()
        } else {
            requestClose()
        }
    }

    val rect = startRect.lerpTo(endRect, blockAnim.value)
    val radiusPx = with(density) { 16.dp.toPx() } * (1f - blockAnim.value)
    // 入场：内容上浮 8→0 淡入；退场：整体下沉 0→24dp 随遮罩淡出
    val contentDy = with(density) {
        ((1f - contentAnim.value) * 8.dp.toPx()) - (exitAnim.value * 24.dp.toPx())
    }
    val barrier = contentAnim.value < 0.999f || exiting

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - exitAnim.value },
    ) {
        // 黑块（唯一入场形变对象）
        Box(
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                .clip(RoundedCornerShape(with(density) { radiusPx.toDp() }))
                .background(Color.Black),
        )

        // 内容层（网格 + 顶栏 + 多选底栏）：裁剪在黑块矩形内，随黑块膨胀「被撑开露出」
        Box(
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                .clipToBounds(),
        ) {
            Box(
                Modifier
                    .offset { IntOffset(-rect.left.roundToInt(), -rect.top.roundToInt()) }
                    .size(with(density) { winW.toDp() }, with(density) { winH.toDp() })
                    .graphicsLayer {
                        alpha = contentAnim.value
                        translationY = contentDy
                    },
            ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 98.dp, bottom = 30.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(images.size, key = { "wall_$it" }) { index ->
                    val url = images[index]
                    val isSel = selected.contains(index)
                    val shape = RoundedCornerShape(18.dp)
                    // 格子滚出视口被 dispose 时清锚点，避免预览关闭时飞向过期坐标（对齐 DetailImageGrid）
                    val anchorKey = PreviewMorphController.anchorKey(MorphHost.WALL, "wall", index)
                    DisposableEffect(anchorKey) {
                        onDispose { PreviewMorphController.clearAnchor(anchorKey) }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(shape)
                            .background(Color(0xFF1A1A1A))
                            .onGloballyPositioned { coords ->
                                PreviewMorphController.reportAnchor(
                                    PreviewMorphController.anchorKey(MorphHost.WALL, "wall", index),
                                    coords.boundsInWindow(),
                                )
                            }
                            .tpCombinedClickable(
                                shape = shape,
                                onLongClick = {
                                    selectMode = true
                                    selected = if (isSel) selected - index else selected + index
                                },
                            ) {
                                if (selectMode) {
                                    selected = if (isSel) selected - index else selected + index
                                } else {
                                    onOpenPreview(index)
                                }
                            },
                    ) {
                        DetailGridImage(url = url, modifier = Modifier.fillMaxSize())
                        if (selectMode) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-6).dp, y = 6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSel) colors.brand else Color(0x59000000))
                                    .border(
                                        width = 2.dp,
                                        color = if (isSel) Color.Transparent else Color(0xCCFFFFFF),
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSel) {
                                    Icon(TpIcons.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 沉浸顶栏：88 黑色渐显带 + 返回圆钮 / 多选态顶栏
            Box(Modifier.fillMaxWidth().height(88.dp).align(Alignment.TopCenter)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(Color.Black, Color.Transparent)),
                        ),
                )
                if (selectMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .height(44.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "取消",
                            fontSize = fs(15),
                            color = Color.White,
                            modifier = Modifier
                                .height(44.dp)
                                .tpClickable(RoundedCornerShape(8.dp)) {
                                    selectMode = false
                                    selected = emptySet()
                                }
                                .padding(horizontal = 4.dp),
                        )
                        Text(
                            "已选 ${selected.size} 张",
                            fontSize = fs(16),
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (selected.size == images.size) "取消全选" else "全选",
                            fontSize = fs(15),
                            color = Color.White,
                            modifier = Modifier
                                .height(44.dp)
                                .tpClickable(RoundedCornerShape(8.dp)) {
                                    selected = if (selected.size == images.size) emptySet() else images.indices.toSet()
                                }
                                .padding(horizontal = 4.dp),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .height(44.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(PreviewGlass.fill)
                                .border(0.5.dp, PreviewGlass.line, CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { requestClose() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(TpIcons.Back, "返回", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Text(
                            "全部图片 · ${images.size} 张",
                            fontSize = fs(16),
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            // 多选底栏
            if (selectMode) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val shape = RoundedCornerShape(22.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(shape)
                            .background(PreviewGlass.fill)
                            .border(0.5.dp, PreviewGlass.line, shape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { collectSelected(selected) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("收藏", fontSize = fs(15), color = Color.White)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(shape)
                            .background(colors.brand)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { requestSave(selected) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (busy) "保存中…" else "保存",
                            fontSize = fs(15),
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                        )
                    }
                }
            }
        }
        }

        // 进场/退场期间整屏点击屏障
        if (barrier) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { },
            )
        }
    }
}
