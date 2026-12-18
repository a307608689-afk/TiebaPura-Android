package com.tiebapura.app.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import com.tiebapura.app.data.image.EmojiLoader
import com.tiebapura.app.data.model.ContentFragment
import com.tiebapura.app.data.model.FragmentType
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpCombinedClickable

private data class LinkRange(val start: Int, val end: Int, val url: String)

/**
 * 详情富文本（M4 批 3）：
 * - TEXT / LINK 混排（LINK 可点 → 外部确认弹窗）；
 * - 行内黄豆表情（EmojiLoader 本地 Bitmap + InlineTextContent；失败退回 `[名]` 文本）；
 * - 表情包片段（带 memePckId/picId）独立图片块（长按收藏）；
 * - 长按整段复制（A11 降级：整段复制，非拖选；表情按 `[名]` 输出）；
 * - 图片片段不在此渲染，由宫格统一展示。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RichText(
    fragments: List<ContentFragment>,
    fallbackText: String,
    fontSize: Int,
    lineHeight: Int,
    textColor: Color,
    modifier: Modifier = Modifier,
    onLinkClick: (String) -> Unit = {},
    onLongPress: (() -> Unit)? = null,
    onMemeLongPress: ((ContentFragment) -> Unit)? = null,
    /** 整段点击（未命中链接时触发；楼层/评论整卡点击回复用） */
    onTap: (() -> Unit)? = null,
) {
    val colors = TpTheme.colors
    val density = LocalDensity.current
    val linkColor = colors.brand

    val emojiUrls = remember(fragments) {
        fragments.filter { it.type == FragmentType.EMOJI && !isMemeFragment(it) && it.imageUrl.isNotEmpty() }
            .map { it.imageUrl }
            .distinct()
    }
    var bitmaps by remember(fragments) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    LaunchedEffect(emojiUrls) {
        for (url in emojiUrls) {
            if (bitmaps.containsKey(url)) continue
            val bmp = EmojiLoader.ensure(url)
            if (bmp != null) {
                bitmaps = bitmaps + (url to bmp)
            }
        }
    }

    val memeFragments = remember(fragments) { fragments.filter { it.type == FragmentType.EMOJI && isMemeFragment(it) } }
    val inlineContent = remember(bitmaps, fontSize, density) {
        val map = HashMap<String, InlineTextContent>()
        val sizeSp = (fontSize * 1.18f)
        val heightSp = (fontSize * 1.45f).sp
        for ((url, bmp) in bitmaps) {
            map["emoji:$url"] = InlineTextContent(
                Placeholder(
                    width = sizeSp.sp,
                    height = heightSp,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                ),
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        map
    }

    val linkRanges = ArrayList<LinkRange>()
    val annotated: AnnotatedString = remember(fragments, bitmaps, fontSize, lineHeight, textColor, linkColor) {
        linkRanges.clear()
        buildAnnotatedString {
            for (f in fragments) {
                when (f.type) {
                    FragmentType.TEXT -> append(f.text)
                    FragmentType.LINK -> {
                        val start = length
                        val display = f.text.ifEmpty { f.link }
                        withStyle(SpanStyle(color = linkColor)) { append(display) }
                        linkRanges.add(LinkRange(start, length, f.link))
                    }
                    FragmentType.EMOJI -> {
                        if (isMemeFragment(f)) {
                            // 表情包独立渲染，不进入行内文本
                        } else if (bitmaps.containsKey(f.imageUrl)) {
                            appendInlineContent("emoji:${f.imageUrl}", f.text.ifEmpty { "[表情]" })
                        } else {
                            append(f.text.ifEmpty { "[表情]" })
                        }
                    }
                    FragmentType.IMAGE -> Unit
                }
            }
            if (length == 0 && fallbackText.isNotEmpty()) append(fallbackText)
        }
    }
    val currentLinks = remember(annotated) { linkRanges.toList() }
    val latestLinkClick by rememberUpdatedState(onLinkClick)
    val latestLongPress by rememberUpdatedState(onLongPress)
    val latestTap by rememberUpdatedState(onTap)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    if (annotated.isNotEmpty() || memeFragments.isEmpty()) {
        Text(
            text = annotated,
            inlineContent = inlineContent,
            style = TextStyle(
                fontSize = fs(fontSize),
                lineHeight = fs(lineHeight),
                color = textColor,
            ),
            onTextLayout = { layout = it },
            modifier = modifier.pointerInput(currentLinks, annotated) {
                detectTapGestures(
                    onTap = { pos ->
                        val off = layout?.getOffsetForPosition(pos) ?: return@detectTapGestures
                        val hit = currentLinks.firstOrNull { off in it.start until it.end }
                        if (hit != null) latestLinkClick(hit.url) else latestTap?.invoke()
                    },
                    onLongPress = {
                        latestLongPress?.invoke()
                    },
                )
            },
        )
    }

    if (memeFragments.isNotEmpty()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (f in memeFragments) {
                val aspect = if ((f.memeWidth ?: 0) > 0 && (f.memeHeight ?: 0) > 0) {
                    f.memeWidth!!.toFloat() / f.memeHeight!!.toFloat()
                } else 1f
                val w = 88.dp
                val h = (88f / aspect.coerceIn(0.5f, 2f)).coerceIn(48f, 132f).dp
                val shape = RoundedCornerShape(Radius.md)
                Box(
                    modifier = Modifier
                        .size(w, h)
                        .clip(shape)
                        .background(colors.bgSurface)
                        .tpCombinedClickable(shape = shape, onLongClick = { onMemeLongPress?.invoke(f) }) { },
                ) {
                    TpAsyncImage(
                        url = f.memeOriginUrl?.ifEmpty { f.imageUrl } ?: f.imageUrl,
                        contentDescription = "表情",
                        targetWidth = 96.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private fun isMemeFragment(f: ContentFragment): Boolean =
    f.type == FragmentType.EMOJI && (f.memePckId ?: 0) > 0 && (f.memePicId ?: 0) > 0
