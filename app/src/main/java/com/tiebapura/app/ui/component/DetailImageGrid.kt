package com.tiebapura.app.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.delay

/**
 * 详情宫格（M4 批 3）：
 * 3 列 / gap 6 / 圆角 18 / 显式总高 / 通栏 336 封顶；图片走 `g_` 命名空间，
 * 失败按 0/2/8/30s 阶梯重试，退页自动取消协程；失败态显示「加载失败」兜底。
 */
@Composable
fun DetailImageGrid(
    images: List<String>,
    cellHeight: Dp,
    modifier: Modifier = Modifier,
    singlePreview: Boolean = false,
    host: MorphHost = MorphHost.DETAIL,
    ownerId: String = "",
    onImageClick: (index: Int) -> Unit = {},
) {
    if (images.isEmpty()) return
    val colors = TpTheme.colors
    val rows = (images.size + 2) / 3
    Column(
        modifier = modifier.widthIn(max = 336.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (r in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (c in 0 until 3) {
                    val idx = r * 3 + c
                    if (idx < images.size) {
                        val shape = RoundedCornerShape(18.dp)
                        val anchorKey = PreviewMorphController.anchorKey(host, ownerId, idx)
                        androidx.compose.runtime.DisposableEffect(anchorKey) {
                            onDispose { PreviewMorphController.clearAnchor(anchorKey) }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(cellHeight)
                                .clip(shape)
                                .background(colors.skeletonBase)
                                .onGloballyPositioned { coords ->
                                    PreviewMorphController.reportAnchor(
                                        anchorKey,
                                        coords.boundsInWindow(),
                                    )
                                }
                                .tpClickable(shape) { onImageClick(if (singlePreview) 0 else idx) },
                        ) {
                            DetailGridImage(url = images[idx], modifier = Modifier.fillMaxSize())
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailGridImage(url: String, modifier: Modifier = Modifier) {
    val colors = TpTheme.colors
    val density = LocalDensity.current
    val targetPx = with(density) { 110.dp.roundToPx() }
    val ns = ImageCache.namespaceOf(original = false, preview = false)
    var bitmap by remember(url) {
        mutableStateOf<Bitmap?>(ImageCache.cached(url, ns, targetPx))
    }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        if (bitmap != null) return@LaunchedEffect
        failed = false
        // 阶梯重试 0 / 2s / 8s / 30s（F-126）；协程随组件销毁自动取消
        for (delayMs in longArrayOf(0L, 2_000L, 8_000L, 30_000L)) {
            if (delayMs > 0) delay(delayMs)
            val bmp = ImageCache.load(
                url = url,
                ns = ns,
                targetWidthPx = targetPx,
                allowPlaceholder = false,
            )
            if (bmp != null) {
                bitmap = bmp
                failed = false
                return@LaunchedEffect
            }
        }
        failed = true
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "图片",
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else if (failed) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("加载失败", fontSize = fs(11), color = colors.textTertiary)
        }
    }
}
