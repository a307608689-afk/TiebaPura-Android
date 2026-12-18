package com.tiebapura.app.ui.component

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.WriteGuard
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.image.EmojiLoader
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.model.EmojiPanelEntry
import com.tiebapura.app.data.model.LocalMemeItem
import com.tiebapura.app.data.model.MemePackage
import com.tiebapura.app.data.model.MemePic
import com.tiebapura.app.data.repository.EmojiCatalog
import com.tiebapura.app.data.repository.LocalMemeStore
import com.tiebapura.app.data.repository.MemeRepository
import com.tiebapura.app.data.repository.ReplyLocalStore
import com.tiebapura.app.data.repository.ReplyRepository
import com.tiebapura.app.data.repository.GlobalUserResult
import com.tiebapura.app.data.repository.UserSearchRepository
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 回复目标：POST = 回帖（新楼层）/ COMMENT = 楼中楼（挂在楼层下） */
enum class ReplyKind { POST, COMMENT }

data class ReplyTarget(
    val kind: ReplyKind,
    val tid: String,
    val forumName: String,
    val forumId: String,
    /** 楼层 pid（COMMENT 必填；POST 可带 floor_num） */
    val floorPid: String = "",
    val floorNum: String = "",
    /** 回复某条楼中楼评论时带 sub_post_id / reply_uid */
    val subPostPid: String = "",
    val replyUid: String = "",
    val replyToName: String = "",
)

/** @ 候选（本帖参与者：名字 + 头像） */
data class MentionCandidate(val name: String, val avatar: String)

// ---- 对齐鸿蒙 ReplySheet 常量 ----
private const val CARD_PAD = 12
private const val INPUT_H = 92
private const val TOOL_H = 44
private const val CARD_GAP = 8
private const val THUMB_H = 56
private const val PANEL_GAP = 12
private const val BOTTOM_GAP = 24
private const val CARD_RADIUS_OPEN = 24
private const val CARD_RADIUS_CLOSED = 33
private const val PANEL_RATIO = 0.42f
private const val MENTION_H = 280
private const val CLOSE_MORPH_MS = 200
private const val MAX_IMAGES = 9
private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024

/** 已选图片/引用图（相册新选：base64 待上传；表情包/本地：imageInfo 直接引用不重传） */
private data class ReplyAttachment(
    val base64: String = "",
    val imageInfo: String = "",
    val url: String = "",
    val thumb: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val thumbBitmap: Bitmap? = null,
)

/** 长按气泡放大预览内容；`name` 非空 = 黄豆（气泡附带 收藏/取消 动作）；`anchor` = 被按格子的窗口矩形（锚点就近弹出） */
private data class BubblePreview(
    val url: String = "",
    val bitmap: Bitmap? = null,
    val name: String? = null,
    val anchor: Rect? = null,
)

/**
 * 回复面板（F-148~F-160，页内覆盖层，**常驻挂载 + show 布尔驱动**）。
 *
 * 材质：纯色不透明（`colors.bgElevated`）+ 分隔线描边，无系统材质/无模糊/无阴影。
 * 动效：胶囊实测矩形 → 零动画占位一帧 → spring(1f, 341f) 膨胀到终态（圆角 33→24），scrim 同步淡入；关闭 200ms 收回。
 * 批 6：图片附件（≤9 张 / 单张 5MB / 缩略图 56 + × / 只发图可发）、上传链（cooluploadpic → apubpost）、
 * 表情包只读面板 / 本地收藏 / 最近表情 30 / 引用已有图（imageInfo 不重传）/ 长按气泡预览。
 */
@Composable
fun ReplySheet(
    show: Boolean,
    anchor: PreviewRect?,
    panelWidth: androidx.compose.ui.unit.Dp,
    target: ReplyTarget?,
    candidates: List<MentionCandidate>,
    onDismiss: () -> Unit,
    onSent: (kind: ReplyKind, newPid: String, content: String, images: List<String>) -> Unit,
    /** 表情面板 tab 行右侧齿轮：打开本地表情管理页（B8 主入口） */
    onOpenMemeManager: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = TpTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val repo = remember { ReplyRepository() }

    val winW = with(density) { config.screenWidthDp.dp.toPx() }
    val winH = with(density) { config.screenHeightDp.dp.toPx() }
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val panelWPx = with(density) { panelWidth.toPx() }

    val progress = remember { Animatable(0f) }
    var fieldValue by remember { mutableStateOf(TextFieldValue("")) }
    val text = fieldValue.text
    var pending by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var emojiMode by remember { mutableStateOf(false) }
    var mentionMode by remember { mutableStateOf(false) }
    var mentionQuery by remember { mutableStateOf("") }
    val userSearchRepo = remember { UserSearchRepository() }
    var mentionResults by remember { mutableStateOf<List<GlobalUserResult>>(emptyList()) }
    var mentionLoading by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(1) } // 0 最近 / 1 黄豆 / 2 表情包 / 3 本地
    var bubble by remember { mutableStateOf<BubblePreview?>(null) }
    var recentNames by remember { mutableStateOf(ReplyLocalStore.recentEmojiNames()) }
    var recentMemes by remember { mutableStateOf(ReplyLocalStore.recentMemes()) }
    var favEmojiNames by remember { mutableStateOf(ReplyLocalStore.favoriteEmojiNames()) }
    val localMemeRev = LocalMemeStore.revision

    // ---- 批 6：附件 / 表情包 / 本地收藏 ----
    var attachments by remember { mutableStateOf<List<ReplyAttachment>>(emptyList()) }
    var localMemes by remember { mutableStateOf<List<LocalMemeItem>>(emptyList()) }
    var memePics by remember { mutableStateOf<List<MemePic>>(emptyList()) }
    var memePackages by remember { mutableStateOf<List<MemePackage>>(emptyList()) }
    var memeLoading by remember { mutableStateOf(false) }
    var memeLoaded by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }

    // 表情面板替换键盘区：面板贴底（高度 = 0.42 屏高），卡片整体上移到面板上方（PANEL_GAP 分离）；
    // 键盘态跟随实时 IME inset（不做自建补位动画），仅模式切换时 230ms 过渡。
    val panelHPx = (winH * PANEL_RATIO).coerceAtMost(winH * 0.5f)
    val gapPx = with(density) { PANEL_GAP.dp.toPx() }
    val bottomGapPx = with(density) { BOTTOM_GAP.dp.toPx() }
    var expectedImePx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(imeBottomPx) {
        if (imeBottomPx > 0) expectedImePx = imeBottomPx.toFloat()
    }
    val bottomTargetPx = when {
        emojiMode -> panelHPx + gapPx + bottomGapPx + navBottomPx
        // 关闭中：卡片随键盘下落滑向屏幕底（不再等 IME inset 归零后 snap 掉一下）
        closing -> navBottomPx + bottomGapPx
        else -> maxOf(navBottomPx.toFloat(), maxOf(expectedImePx, imeBottomPx.toFloat())) + bottomGapPx
    }
    val bottomAnim = remember { Animatable(0f) }
    var lastEmojiMode by remember { mutableStateOf(emojiMode) }
    LaunchedEffect(bottomTargetPx, emojiMode, closing) {
        val modeChanged = lastEmojiMode != emojiMode
        lastEmojiMode = emojiMode
        when {
            modeChanged -> bottomAnim.animateTo(bottomTargetPx, tween(230))
            // 关闭：与 morph 同向同节奏平滑下落
            closing -> bottomAnim.animateTo(bottomTargetPx, tween(220, easing = FastOutLinearInEasing))
            // 打开/键盘升降：跟随实时 inset，同帧同步，不叠加自建动画
            else -> bottomAnim.snapTo(bottomTargetPx)
        }
    }
    val bottomPx = bottomAnim.value

    val entries = remember { EmojiCatalog.emojiPanelEntries() }

    // 对齐鸿蒙：输入缓冲里每个表情占一个占位字符（私有区 U+E000+序号，一表情一字符 → 退格一次整删），
    // 输入框自绘「文字 + 表情位图」混排预览，发送时 sendTextOf 还原成 `#(名称)`。
    val slotToName = remember(entries) {
        entries.mapIndexed { i, e -> (0xE000 + i).toChar() to e.name }.toMap()
    }
    val nameToSlot = remember(slotToName) {
        slotToName.entries.associate { (slot, name) -> name to slot }
    }
    fun sendTextOf(buf: String): String = buildString {
        for (ch in buf) {
            val n = slotToName[ch]
            if (n != null) append("#($n)") else append(ch)
        }
    }
    var inputLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val textMeasurer = rememberTextMeasurer()
    val emojiFallbackStyle = TextStyle(fontSize = fs(10), color = colors.textTertiary)
    val emojiImages = remember { mutableStateMapOf<Char, ImageBitmap>() }
    LaunchedEffect(text) {
        val needed = text.filter { slotToName.containsKey(it) }.toSet()
        for (c in needed) {
            if (emojiImages.containsKey(c)) continue
            val name = slotToName[c] ?: continue
            val url = EmojiCatalog.emojiUrlOfName(name)
            if (url.isEmpty()) continue
            val bmp = runCatching { EmojiLoader.ensure(url) }.getOrNull()
            if (bmp != null) emojiImages[c] = bmp.asImageBitmap()
        }
    }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    // @ 联网搜人（对齐鸿蒙 onMentionKeywordChange/doMentionSearch：防抖 400ms → searchUserGlobal → exact + fuzzy 前 20）
    LaunchedEffect(mentionMode, mentionQuery) {
        if (!mentionMode) {
            mentionResults = emptyList()
            mentionLoading = false
            return@LaunchedEffect
        }
        val kw = mentionQuery.trim()
        if (kw.isEmpty()) {
            mentionResults = emptyList()
            mentionLoading = false
            return@LaunchedEffect
        }
        mentionLoading = true
        delay(400)
        val res = runCatching { userSearchRepo.searchUserGlobal(kw, 1, 20) }
        if (mentionQuery.trim() != kw) return@LaunchedEffect
        res.onSuccess { data ->
            val list = ArrayList<GlobalUserResult>()
            data.exact?.let { list.add(it) }
            for (u in data.list) {
                if (list.size >= 20) break
                list.add(u)
            }
            mentionResults = list
            mentionLoading = false
        }.onFailure {
            mentionResults = emptyList()
            mentionLoading = false
            toast("搜索用户失败，请稍后重试")
        }
    }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_IMAGES),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val remain = (MAX_IMAGES - attachments.size).coerceAtLeast(0)
                var skipped = 0
                val added = ArrayList<ReplyAttachment>()
                for (u in uris.take(remain)) {
                    val raw = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(u)?.use { it.readBytes() }
                        }.getOrNull()
                    }
                    // 超 5MB 原图先本地压缩（EXIF 回正 + 长边≤4096 降采样 + JPEG 逐档降质），
                    // 绝大多数相机直出照片能压进上限；压不进（解码失败/极端小图仍超）再走跳过。
                    // ≤5MB 的图原样直传，不重编码（零画质损失，与上游行为一致）。
                    val bytes = raw?.let { data ->
                        withContext(Dispatchers.IO) { shrinkReplyImage(data) }
                    }
                    if (bytes == null || bytes.size > MAX_IMAGE_BYTES) {
                        skipped++
                        continue
                    }
                    val b64 = runCatching { Base64.encodeToString(bytes, Base64.NO_WRAP) }.getOrNull()
                    if (b64.isNullOrEmpty()) {
                        skipped++
                        continue
                    }
                    val thumb = withContext(Dispatchers.IO) { decodeReplyThumb(bytes) }
                    added.add(ReplyAttachment(base64 = b64, thumbBitmap = thumb))
                }
                attachments = attachments + added
                pending = false
                when {
                    added.isNotEmpty() -> toast(
                        if (skipped > 0) "已选 ${attachments.size}/$MAX_IMAGES（$skipped 张超过 5MB 已跳过）"
                        else "已选 ${attachments.size}/$MAX_IMAGES 张图片",
                    )
                    skipped > 0 -> toast("图片超过 5MB，无法上传，请换一张")
                }
            }
        }
    }

    fun addRemoteAttachment(url: String, thumb: String, w: Int, h: Int, picId: String = "") {
        if (attachments.size >= MAX_IMAGES) {
            toast("最多 $MAX_IMAGES 张图片")
            return
        }
        val hash = repo.extractPicHash(url)
        if (hash.isEmpty()) {
            toast("该表情暂不支持发送")
            return
        }
        attachments = attachments + ReplyAttachment(
            imageInfo = "$hash,$w,$h,false",
            url = url,
            thumb = thumb.ifEmpty { url },
            width = w,
            height = h,
        )
        pending = false
        ReplyLocalStore.recordRecentMeme(url, thumb, w, h, picId)
        recentMemes = ReplyLocalStore.recentMemes()
    }

    LaunchedEffect(show) {
        if (show) {
            closing = false
            fieldValue = TextFieldValue("")
            pending = false
            sending = false
            emojiMode = false
            mentionMode = false
            mentionQuery = ""
            tab = 1
            bubble = null
            recentNames = ReplyLocalStore.recentEmojiNames()
            recentMemes = ReplyLocalStore.recentMemes()
            favEmojiNames = ReplyLocalStore.favoriteEmojiNames()
            attachments = emptyList()
            progress.snapTo(0f)
            delay(16) // 零动画占位一帧
            // 卡片 morph 与键盘同帧起步：morph 不阻塞，键盘立刻唤起
            launch { progress.animateTo(1f, spring(dampingRatio = 1f, stiffness = 341f)) }
            runCatching { focusRequester.requestFocus() } // 单次干净聚焦（禁止 hide→show 重试循环）
            keyboard?.show()
        } else if (progress.value > 0f) {
            closing = true
            keyboard?.hide() // 先收键盘，卡片收回与键盘下落同步
            bubble = null
            // 关闭时长按当前展开度缩放：刚打开一点就关 → 更快收回（对齐鸿蒙 200ms / 最小 130ms）
            val duration = (CLOSE_MORPH_MS * progress.value).coerceIn(130f, CLOSE_MORPH_MS.toFloat()).toInt()
            progress.animateTo(0f, tween(duration, easing = FastOutLinearInEasing))
            closing = false
        }
    }

    // 表情包数据预取：面板一打开就在后台并行拉（我的表情 + 商店），带 5 分钟缓存 → 点「表情包」tab 秒出
    LaunchedEffect(show, tab, localMemeRev) {
        if (show && !memeLoaded && !memeLoading) {
            memeLoading = true
            coroutineScope {
                val myDeferred = async { MemeRepository.loadMyMemeCached() }
                val shopDeferred = async { MemeRepository.loadMemeShopCached() }
                val my = myDeferred.await()
                val shop = shopDeferred.await()
                val allPackages = shop.orEmpty()
                val collectedIds = my?.packageIds.orEmpty().toSet()
                memePics = my?.pics.orEmpty()
                memePackages = buildList {
                    addAll(allPackages.filter { it.pckId in collectedIds })
                    addAll(allPackages.filter { it.pckId !in collectedIds })
                }
            }
            memeLoading = false
            memeLoaded = true
        }
        // 本地收藏每次切到「本地」tab 重读（管理页增删/排序后即时可见）
        if (show && tab == 3) {
            localMemes = runCatching { LocalMemeStore.load() }.getOrDefault(emptyList())
        }
    }

    if (!show && progress.value <= 0f) return

    val cardHDp = CARD_PAD * 2 + INPUT_H + CARD_GAP + TOOL_H +
        (if (attachments.isNotEmpty()) THUMB_H + CARD_GAP else 0) +
        (if (mentionMode) MENTION_H + CARD_GAP else 0)
    val cardHPx = with(density) { cardHDp.dp.toPx() }
    val finalRect = PreviewRect(
        left = (winW - panelWPx) / 2f,
        top = winH - bottomPx - cardHPx,
        width = panelWPx,
        height = cardHPx,
    )
    val startRect = anchor ?: PreviewRect(
        left = (winW - panelWPx * 0.6f) / 2f,
        top = winH - bottomPx - with(density) { 46.dp.toPx() },
        width = panelWPx * 0.6f,
        height = with(density) { 46.dp.toPx() },
    )
    val p = progress.value
    val rect = startRect.lerpTo(finalRect, p)
    val radiusPx = with(density) { (CARD_RADIUS_CLOSED + (CARD_RADIUS_OPEN - CARD_RADIUS_CLOSED) * p).dp.toPx() }
    // 回复卡与表情面板统一纯色（不透明），描边用主题分隔线
    val cardBg = colors.bgElevated
    val cardLine = colors.divider

    // 在当前光标/选区处插入（表情占位字符或 @昵称），插入后光标落在插入内容之后
    fun insertSlotString(slotStr: String) {
        val v = fieldValue
        val start = v.selection.start.coerceIn(0, v.text.length)
        val end = v.selection.end.coerceIn(0, v.text.length)
        val newText = v.text.substring(0, start) + slotStr + v.text.substring(end)
        fieldValue = TextFieldValue(newText, selection = TextRange(start + slotStr.length))
        pending = false
    }

    fun insertEmoji(entry: EmojiPanelEntry) {
        val slot = nameToSlot[entry.name]
        insertSlotString(slot?.toString() ?: "#(${entry.name})")
        ReplyLocalStore.recordRecentEmoji(entry.name)
        recentNames = ReplyLocalStore.recentEmojiNames()
    }

    fun publish() {
        val t = target ?: return
        if (sending || closing) return
        val content = sendTextOf(fieldValue.text).trim()
        if (content.isEmpty() && attachments.isEmpty()) {
            toast("请输入回复内容或选择图片")
            return
        }
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        if (!pending) {
            pending = true
            toast("再次点击发布，确认发布这条回复")
            return
        }
        val currentAttachments = attachments
        scope.launch {
            sending = true
            val guardKind = when {
                currentAttachments.isNotEmpty() -> WriteGuard.Kind.IMAGE
                t.kind == ReplyKind.COMMENT -> WriteGuard.Kind.COMMENT
                else -> WriteGuard.Kind.REPLY
            }
            val guardErr = runCatching {
                WriteGuard.acquire(guardKind, t.tid, t.floorPid, content)
            }.exceptionOrNull()
            if (guardErr != null) {
                sending = false
                pending = false
                toast(guardErr.message ?: "操作太频繁，请稍后再试")
                return@launch
            }
            val res = runCatching {
                if (currentAttachments.isNotEmpty()) {
                    // 带图：先逐张上传（引用已有图直接跳过），从第 2 张起节流 1.2s，再 apubpost
                    val infos = ArrayList<String>()
                    val srcs = ArrayList<String>()
                    var uploaded = 0
                    for (a in currentAttachments) {
                        if (a.imageInfo.isNotEmpty()) {
                            infos.add(a.imageInfo)
                            srcs.add(a.url)
                            continue
                        }
                        if (uploaded > 0) delay(1200)
                        val up = repo.uploadReplyPicture(a.base64, t.forumName)
                        infos.add(up.imageInfo)
                        srcs.add(up.imageBaseSrc.ifEmpty { up.remoteUrl })
                        uploaded++
                    }
                    val result = repo.publishImageReply(
                        forumName = t.forumName,
                        tid = t.tid,
                        postPid = if (t.kind == ReplyKind.COMMENT) t.floorPid else "",
                        content = content,
                        imageInfos = infos,
                        forumId = t.forumId,
                        floorNum = t.floorNum,
                        replyUid = t.replyUid,
                        subPostPid = t.subPostPid,
                    )
                    result to srcs
                } else if (t.kind == ReplyKind.COMMENT) {
                    repo.publishComment(
                        forumName = t.forumName,
                        tid = t.tid,
                        postPid = t.floorPid,
                        content = content,
                        forumId = t.forumId,
                        replyUid = t.replyUid,
                        subPostPid = t.subPostPid,
                    ) to emptyList<String>()
                } else {
                    repo.publishReply(
                        forumName = t.forumName,
                        tid = t.tid,
                        content = content,
                        forumId = t.forumId,
                        floorNum = t.floorNum,
                    ) to emptyList<String>()
                }
            }
            sending = false
            pending = false
            res.onSuccess { (r, imgs) ->
                WriteGuard.settle(guardKind, true, "")
                toast("回复成功")
                onSent(t.kind, r.newPid.orEmpty(), content, imgs)
                onDismiss()
            }.onFailure { e ->
                WriteGuard.settle(guardKind, false, e.message ?: "")
                toast(e.message ?: "回复失败，请稍后重试")
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // scrim（随 morph 同步淡入）
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p }
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { if (!sending && !closing) onDismiss() },
        )

        // 回复卡
        val contentAlpha = if (closing) ((p - 0.35f) / 0.65f).coerceIn(0f, 1f) else 1f
        Box(
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                .clip(RoundedCornerShape(with(density) { radiusPx.toDp() }))
                .background(cardBg)
                .border(0.5.dp, cardLine, RoundedCornerShape(with(density) { radiusPx.toDp() }))
                // 关闭期间锁输入：避免收回动画中误触
                .pointerInput(closing) {
                    if (closing) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = contentAlpha }
                    .padding(CARD_PAD.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(INPUT_H.dp)) {
                    // 自绘混排层（底层）：正常文字 + 表情位图，与 BasicTextField 共用同一 TextLayoutResult → 光标/换行/选区对齐
                    Canvas(Modifier.fillMaxSize()) {
                        val lr = inputLayout ?: return@Canvas
                        drawText(lr, color = colors.textPrimary)
                        for (i in text.indices) {
                            val slot = text[i]
                            if (!slotToName.containsKey(slot)) continue
                            val box = lr.getBoundingBox(i)
                            val img = emojiImages[slot]
                            if (img == null) {
                                // 位图未就绪/离线缺失：文本兜底占位，避免不可见字符
                                val name = slotToName[slot].orEmpty()
                                drawText(
                                    textMeasurer = textMeasurer,
                                    text = "[$name]",
                                    topLeft = Offset(box.left, box.top),
                                    style = emojiFallbackStyle,
                                    maxLines = 1,
                                )
                                continue
                            }
                            val side = (box.height * 0.95f).coerceAtLeast(1f)
                            val cx = box.left + box.width / 2f
                            val cy = box.top + box.height / 2f
                            val sideInt = side.roundToInt().coerceAtLeast(1)
                            drawImage(
                                image = img,
                                dstOffset = IntOffset(
                                    (cx - side / 2f).roundToInt(),
                                    (cy - side / 2f).roundToInt(),
                                ),
                                dstSize = IntSize(sideInt, sideInt),
                                filterQuality = FilterQuality.Medium,
                            )
                        }
                    }
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { fieldValue = it; pending = false },
                        textStyle = TextStyle(fontSize = fs(15), color = Color.Transparent),
                        cursorBrush = SolidColor(colors.brand),
                        onTextLayout = { inputLayout = it },
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focusRequester),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxSize()) {
                                if (text.isEmpty()) {
                                    Text(
                                        target?.replyToName?.takeIf { it.isNotEmpty() }
                                            ?.let { "回复 @$it" } ?: "写回复…",
                                        fontSize = fs(15),
                                        color = colors.textTertiary,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }
                Spacer(Modifier.height(CARD_GAP.dp))

                // 已选图片缩略图行（56dp 单行横向滚动 + 右上 ×）
                if (attachments.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().height(THUMB_H.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(attachments.size, key = { "att_$it" }) { idx ->
                            val att = attachments.getOrNull(idx) ?: return@items
                            Box(
                                modifier = Modifier
                                    .size(THUMB_H.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.bgSurface),
                            ) {
                                when {
                                    att.thumbBitmap != null -> Image(
                                        bitmap = att.thumbBitmap.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    att.url.isNotEmpty() -> RemoteThumb(att.thumb.ifEmpty { att.url }, 56)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x99000000))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            attachments = attachments.filterIndexed { i, _ -> i != idx }
                                            pending = false
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(TpIcons.Close, "移除图片", tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(CARD_GAP.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(TOOL_H.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (emojiMode) {
                                    emojiMode = false
                                    keyboard?.show()
                                } else {
                                    emojiMode = true
                                    mentionMode = false
                                    keyboard?.hide()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (emojiMode) TpIcons.Keyboard else TpIcons.Face,
                            "表情/键盘",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                mentionMode = !mentionMode
                                if (mentionMode) {
                                    emojiMode = false
                                    keyboard?.hide()
                                } else {
                                    mentionQuery = ""
                                    mentionResults = emptyList()
                                    mentionLoading = false
                                    keyboard?.show()
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(TpIcons.At, "@", tint = colors.textSecondary, modifier = Modifier.size(22.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (attachments.size >= MAX_IMAGES) {
                                    toast("最多 $MAX_IMAGES 张图片")
                                } else {
                                    runCatching {
                                        pickLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    }.onFailure { toast("无法打开相册") }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(TpIcons.Picture, "添加图片", tint = colors.textSecondary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    val sendShape = RoundedCornerShape(18.dp)
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .shadow(10.dp, sendShape, clip = false)
                            .clip(sendShape)
                            .background(Color(0xFF3173FF))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { publish() }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Text(
                                if (pending) "确认发布" else "发布",
                                fontSize = fs(14),
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            )
                        }
                    }
                }

                if (mentionMode) {
                    Spacer(Modifier.height(CARD_GAP.dp))
                    Column(Modifier.fillMaxWidth().height(MENTION_H.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "@",
                                fontSize = fs(15),
                                fontWeight = FontWeight.Medium,
                                color = colors.brand,
                                modifier = Modifier.width(16.dp),
                            )
                            BasicTextField(
                                value = mentionQuery,
                                onValueChange = { mentionQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = fs(13), color = colors.textPrimary),
                                cursorBrush = SolidColor(colors.brand),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(17.dp))
                                    .background(colors.bgSurface)
                                    .padding(horizontal = 12.dp),
                                decorationBox = { inner ->
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                        if (mentionQuery.isEmpty()) {
                                            Text("搜索要 @ 的用户", fontSize = fs(13), color = colors.textTertiary)
                                        }
                                        inner()
                                    }
                                },
                            )
                            Text(
                                "取消",
                                fontSize = fs(13),
                                color = colors.textSecondary,
                                modifier = Modifier
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        mentionMode = false
                                        mentionQuery = ""
                                        mentionResults = emptyList()
                                        mentionLoading = false
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val q = mentionQuery.trim()
                        fun pick(name: String) {
                            insertSlotString("@$name ")
                            mentionMode = false
                            mentionQuery = ""
                            mentionResults = emptyList()
                            mentionLoading = false
                            keyboard?.show()
                        }
                        when {
                            q.isEmpty() -> {
                                if (candidates.isEmpty()) {
                                    Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                                        Text("暂无本帖参与者", fontSize = fs(13), color = colors.textTertiary)
                                    }
                                } else {
                                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                                        items(candidates, key = { "mc_${it.name}" }) { c ->
                                            MentionRow(name = c.name, intro = "", avatar = c.avatar) { pick(c.name) }
                                        }
                                    }
                                }
                            }
                            mentionLoading -> {
                                Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                                    Text("搜索中…", fontSize = fs(13), color = colors.textTertiary)
                                }
                            }
                            mentionResults.isEmpty() -> {
                                Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                                    Text("没有找到相关用户", fontSize = fs(13), color = colors.textTertiary)
                                }
                            }
                            else -> {
                                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                                    items(
                                        mentionResults.size,
                                        key = { "mu_${mentionResults[it].userId}_${mentionResults[it].showName}" },
                                    ) { i ->
                                        val u = mentionResults[i]
                                        MentionRow(name = u.showName, intro = u.intro, avatar = u.avatar) {
                                            pick(u.showName)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 表情面板（独立圆角块，与卡片 PANEL_GAP 分离；替换键盘区，贴底留同底距）
        if (emojiMode) {
            val panelTop = winH - panelHPx - navBottomPx - bottomGapPx
            val shape = RoundedCornerShape(24.dp)
            Box(
                Modifier
                    .offset { IntOffset(rect.left.roundToInt(), panelTop.roundToInt()) }
                    .size(with(density) { rect.width.toDp() }, with(density) { panelHPx.toDp() })
                    .graphicsLayer {
                        alpha = if (closing) ((p - 0.35f) / 0.65f).coerceIn(0f, 1f) else p
                    }
                    .clip(shape)
                    .background(cardBg)
                    .border(0.5.dp, cardLine, shape),
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        listOf("最近", "黄豆", "表情包", "本地").forEachIndexed { idx, label ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { tab = idx },
                            ) {
                                Text(
                                    label,
                                    fontSize = fs(14),
                                    fontWeight = if (tab == idx) FontWeight.Medium else FontWeight.Normal,
                                    color = if (tab == idx) colors.brand else colors.textSecondary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    Modifier
                                        .width(18.dp)
                                        .height(2.dp)
                                        .clip(RoundedCornerShape(1.dp))
                                        .background(if (tab == idx) colors.brand else Color.Transparent),
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        // 表情管理页入口（F-182 主入口：tab 行右侧齿轮）
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgSurface)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    bubble = null
                                    onOpenMemeManager()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                TpIcons.Gear,
                                contentDescription = "表情管理",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    when (tab) {
                        0 -> {
                            val emojiList = recentNames.mapNotNull { n ->
                                val url = EmojiCatalog.emojiUrlOfName(n)
                                if (url.isEmpty()) null else EmojiPanelEntry(n, url)
                            }
                            if (emojiList.isEmpty() && recentMemes.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("还没有最近使用的表情", fontSize = fs(13), color = colors.textTertiary)
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(7),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (emojiList.isNotEmpty()) {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            Text(
                                                "最近黄豆",
                                                fontSize = fs(12),
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(vertical = 4.dp),
                                            )
                                        }
                                        items(emojiList.size, key = { "re_${emojiList[it].name}" }) { i ->
                                            val e = emojiList[i]
                                            EmojiCell(
                                                entry = e,
                                                onTap = { insertEmoji(e) },
                                                onLongPressStart = { rect ->
                                                    bubble = BubblePreview(url = e.url, name = e.name, anchor = rect)
                                                },
                                            )
                                        }
                                    }
                                    if (recentMemes.isNotEmpty()) {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            Text(
                                                "最近表情",
                                                fontSize = fs(12),
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(vertical = 4.dp),
                                            )
                                        }
                                        items(recentMemes.size, key = { "rm_${recentMemes[it].url}" }) { i ->
                                            val m = recentMemes[i]
                                            MemeCell(
                                                thumb = m.thumbnail.ifEmpty { m.url },
                                                onClick = { addRemoteAttachment(m.url, m.thumbnail, m.width, m.height, m.picId) },
                                                onLongPress = { bubble = BubblePreview(url = m.thumbnail.ifEmpty { m.url }) },
                                                onLongRelease = { bubble = null },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            val favEntries = favEmojiNames.mapNotNull { n ->
                                val url = EmojiCatalog.emojiUrlOfName(n)
                                if (url.isEmpty()) null else EmojiPanelEntry(n, url)
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(7),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (favEntries.isNotEmpty()) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "fav_header") {
                                        Text(
                                            "收藏",
                                            fontSize = fs(12),
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(vertical = 4.dp),
                                        )
                                    }
                                    items(favEntries.size, key = { "fav_${favEntries[it].name}" }) { i ->
                                        val e = favEntries[i]
                                        EmojiCell(
                                            entry = e,
                                            onTap = { insertEmoji(e) },
                                            onLongPressStart = { rect ->
                                                bubble = BubblePreview(url = e.url, name = e.name, anchor = rect)
                                            },
                                        )
                                    }
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "all_header") {
                                        Text(
                                            "全部黄豆",
                                            fontSize = fs(12),
                                            color = colors.textSecondary,
                                            modifier = Modifier.padding(vertical = 4.dp),
                                        )
                                    }
                                }
                                items(entries.size, key = { "em_${entries[it].name}" }) { i ->
                                    val e = entries[i]
                                    EmojiCell(
                                        entry = e,
                                        onTap = { insertEmoji(e) },
                                        onLongPressStart = { rect ->
                                            bubble = BubblePreview(url = e.url, name = e.name, anchor = rect)
                                        },
                                    )
                                }
                            }
                        }
                        2 -> {
                            if (memeLoading && memePics.isEmpty() && memePackages.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.brand,
                                    )
                                }
                            } else if (memePics.isEmpty() && memePackages.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("表情包加载失败，请检查网络后重试", fontSize = fs(13), color = colors.textTertiary)
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(7),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentPadding = PaddingValues(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (memePics.isNotEmpty()) {
                                        item(span = { GridItemSpan(maxLineSpan) }) {
                                            Text(
                                                "收藏的表情",
                                                fontSize = fs(12),
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(vertical = 4.dp),
                                            )
                                        }
                                        items(memePics.size, key = { "mp_${memePics[it].picId.ifEmpty { memePics[it].url }}" }) { i ->
                                            val pic = memePics[i]
                                            MemeCell(
                                                thumb = pic.thumbnail.ifEmpty { pic.url },
                                                onClick = { addRemoteAttachment(pic.url, pic.thumbnail, pic.width, pic.height, pic.picId) },
                                                onLongPress = { rect ->
                                                    bubble = BubblePreview(url = pic.thumbnail.ifEmpty { pic.url }, anchor = rect)
                                                },
                                                onLongRelease = { bubble = null },
                                            )
                                        }
                                    }
                                    memePackages.forEach { pkg ->
                                        item(span = { GridItemSpan(maxLineSpan) }, key = "pkg_h_${pkg.pckId}") {
                                            Text(
                                                pkg.name.ifEmpty { "表情包" },
                                                fontSize = fs(12),
                                                fontWeight = FontWeight.Medium,
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(vertical = 4.dp),
                                            )
                                        }
                                        items(pkg.pics.size, key = { "pkg_${pkg.pckId}_${pkg.pics[it].picId.ifEmpty { it.toString() }}" }) { i ->
                                            val pic = pkg.pics[i]
                                            MemeCell(
                                                thumb = pic.thumbnail.ifEmpty { pic.url },
                                                onClick = { addRemoteAttachment(pic.url, pic.thumbnail, pic.width, pic.height, pic.picId) },
                                                onLongPress = { rect ->
                                                    bubble = BubblePreview(url = pic.thumbnail.ifEmpty { pic.url }, anchor = rect)
                                                },
                                                onLongRelease = { bubble = null },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            if (localMemes.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("还没有本地收藏的表情", fontSize = fs(13), color = colors.textTertiary)
                                        Spacer(Modifier.height(4.dp))
                                        Text("长按帖子里的表情即可收藏", fontSize = fs(11), color = colors.textTertiary)
                                    }
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(7),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(localMemes.size, key = { "lm_${localMemes[it].url}" }) { i ->
                                        val item = localMemes[i]
                                        MemeCell(
                                            thumb = item.thumb.ifEmpty { item.url },
                                            onClick = { addRemoteAttachment(item.url, item.thumb, item.width, item.height) },
                                            onLongPress = { rect ->
                                                bubble = BubblePreview(url = item.thumb.ifEmpty { item.url }, anchor = rect)
                                            },
                                            onLongRelease = { bubble = null },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 长按气泡放大预览
        val b = bubble
        if (b != null) {
            // 气泡外透明点击层：点外部收起气泡（黄豆气泡带收藏动作，点收藏/取消后收起）
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { bubble = null },
            )
            // 锚点定位（对齐上游 bindPopup 口径）：气泡出现在被按格子正上方、横向对齐格子中心
            // （左右钳制不越屏；上方放不下时改从格子下方弹出）。
            val anchorRect = b.anchor
            val bubbleWPx = with(density) { 96.dp.toPx() }
            val bubbleHPx = with(density) { (if (b.name != null) 136.dp else 96.dp).toPx() }
            val edgeMargin = with(density) { 8.dp.toPx() }
            val bubblePos: IntOffset = if (anchorRect != null) {
                val x = (anchorRect.center.x - bubbleWPx / 2f)
                    .coerceIn(edgeMargin, (winW - bubbleWPx - edgeMargin).coerceAtLeast(edgeMargin))
                val aboveTop = anchorRect.top - edgeMargin - bubbleHPx
                val y = if (aboveTop >= edgeMargin) {
                    aboveTop
                } else {
                    minOf(anchorRect.bottom + edgeMargin, winH - bubbleHPx - edgeMargin)
                }
                IntOffset(x.roundToInt(), y.roundToInt())
            } else {
                // 兜底（无锚点时）：面板上方居中
                IntOffset(
                    ((winW - bubbleWPx) / 2f).roundToInt(),
                    (winH - bottomPx - with(density) { 128.dp.toPx() } - bubbleHPx).roundToInt(),
                )
            }
            Column(
                modifier = Modifier
                    .offset { bubblePos }
                    .width(96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(cardBg)
                        .border(0.5.dp, cardLine, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (b.bitmap != null) {
                        Image(
                            bitmap = b.bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(64.dp),
                        )
                    } else if (b.name != null) {
                        EmojiBitmap(url = b.url, size = 64, fallback = b.name)
                    } else if (b.url.isNotEmpty()) {
                        RemoteThumb(b.url, 64)
                    }
                }
                val name = b.name
                if (name != null) {
                    val fav = favEmojiNames.contains(name)
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (fav) colors.bgSurface else colors.brand)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                val added = runCatching { ReplyLocalStore.toggleFavoriteEmoji(name) }.getOrDefault(false)
                                favEmojiNames = ReplyLocalStore.favoriteEmojiNames()
                                bubble = null
                                toast(if (added) "已收藏" else "已取消收藏")
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (fav) "取消收藏" else "收藏",
                            fontSize = fs(13),
                            fontWeight = FontWeight.Medium,
                            color = if (fav) colors.textPrimary else Color.White,
                        )
                    }
                }
            }
        }
    }
}

/** 相册缩略图解码（采样到 ~200px，避免整图解码占内存） */
private fun decodeReplyThumb(bytes: ByteArray): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxSide / sample > 200) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}.getOrNull()

/**
 * 超 [MAX_IMAGE_BYTES] 的原图先本地压缩到上限内（不改变「单张 ≤5MB」的守门口径，只是把
 * 相机直出的大照片压进去而不是直接拒绝）。压缩链：
 * ① EXIF 方向回正（Bitmap 解码会丢拍摄方向）→ ② 长边 >4096 按 inSampleSize 降采样 →
 * ③ JPEG 质量 80/60/45/35 逐档压缩 → ④ 仍超限长边减半重试（下限 1280）。
 * 压不进上限（解码失败 / 极端小尺寸纯噪声图）返回 null → 走原「超过 5MB 已跳过」路径。
 * ≤5MB 的原图原样返回，不重编码（零画质损失）。
 */
private fun shrinkReplyImage(bytes: ByteArray): ByteArray? = runCatching {
    if (bytes.size <= MAX_IMAGE_BYTES) return@runCatching bytes
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
    val oriented = orientReplyImageByExif(bytes, src)

    var bitmap = oriented
    try {
        while (true) {
            for (q in intArrayOf(80, 60, 45, 35)) {
                val out = java.io.ByteArrayOutputStream()
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, q, out) && out.size() <= MAX_IMAGE_BYTES) {
                    return@runCatching out.toByteArray()
                }
            }
            val longEdge = maxOf(bitmap.width, bitmap.height)
            if (longEdge <= 1280) break
            bitmap = Bitmap.createScaledBitmap(bitmap, bitmap.width / 2, bitmap.height / 2, true)
        }
        null
    } finally {
        if (bitmap !== oriented) bitmap.recycle()
        oriented.recycle()
    }
}.getOrNull()

/** 按 EXIF 方向回正（超限图重编码会丢拍摄方向；无 EXIF / 读取失败原样返回） */
@Suppress("DEPRECATION")
private fun orientReplyImageByExif(bytes: ByteArray, src: Bitmap): Bitmap = runCatching {
    val exif = android.media.ExifInterface(java.io.ByteArrayInputStream(bytes))
    val orientation = exif.getAttributeInt(
        android.media.ExifInterface.TAG_ORIENTATION,
        android.media.ExifInterface.ORIENTATION_NORMAL,
    )
    val degrees = when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) {
        src
    } else {
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postRotate(degrees) }, true)
    }
}.getOrDefault(src)

/** @ 候选行：头像 + 昵称 + 简介（联网搜人/本帖参与者共用） */
@Composable
private fun MentionRow(
    name: String,
    intro: String,
    avatar: String,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(colors.skeletonBase),
            contentAlignment = Alignment.Center,
        ) {
            if (avatar.isNotEmpty()) {
                TpAsyncImage(
                    url = avatar,
                    contentDescription = name,
                    targetWidth = 32.dp,
                    allowPlaceholder = true,
                    modifier = Modifier.fillMaxSize(),
                    fallback = { AvatarPlaceholder(32.dp) },
                )
            } else {
                AvatarPlaceholder(32.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                name,
                fontSize = fs(14),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (intro.isNotEmpty()) {
                Text(
                    intro,
                    fontSize = fs(11),
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EmojiCell(
    entry: EmojiPanelEntry,
    onTap: () -> Unit,
    onLongPressStart: (Rect) -> Unit,
) {
    var cellBounds by remember { mutableStateOf<Rect?>(null) }
    Box(
        modifier = Modifier
            .size(40.dp)
            .onGloballyPositioned { cellBounds = it.boundsInWindow() }
            .pointerInput(entry.name) {
                detectTapGestures(
                    onLongPress = { cellBounds?.let(onLongPressStart) },
                    onTap = { onTap() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        EmojiBitmap(url = entry.url, size = 32, fallback = entry.name)
    }
}

/** 表情包 / 本地收藏格子（40dp 圆角 6，点击发送，长按气泡放大） */
@Composable
private fun MemeCell(
    thumb: String,
    onClick: () -> Unit,
    onLongPress: (Rect) -> Unit,
    onLongRelease: () -> Unit,
) {
    var armed by remember { mutableStateOf(false) }
    var cellBounds by remember { mutableStateOf<Rect?>(null) }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x0D000000))
            .onGloballyPositioned { cellBounds = it.boundsInWindow() }
            .pointerInput(thumb) {
                detectTapGestures(
                    onLongPress = {
                        armed = true
                        cellBounds?.let(onLongPress)
                    },
                    onPress = {
                        tryAwaitRelease()
                        if (armed) {
                            armed = false
                            onLongRelease()
                        }
                    },
                    onTap = { if (!armed) onClick() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        RemoteThumb(thumb, 40)
    }
}

@Composable
private fun EmojiBitmap(url: String, size: Int, fallback: String = "") {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) { bmp = EmojiLoader.ensure(url) }
    val b = bmp
    if (b != null) {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size.dp),
        )
    } else if (fallback.isNotEmpty()) {
        // 离线且内置包也缺该表情时的文本兜底（不出现空白格子）
        Text(
            "[${fallback.take(2)}]",
            fontSize = fs(9),
            color = TpTheme.colors.textTertiary,
            maxLines = 1,
        )
    } else {
        Box(Modifier.size(size.dp))
    }
}

/** 回复面板缩略图下载并发闸门（避免一屏几十张表情包同时发请求） */
private val replyThumbGate = Semaphore(6)

@Composable
private fun RemoteThumb(url: String, size: Int) {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) {
        // 按显示尺寸取小档（3x 像素），不再整图下载/解码
        val targetPx = (size * 3).coerceAtLeast(96)
        bmp = runCatching {
            replyThumbGate.withPermit {
                ImageCache.load(url, ImageCache.namespaceOf(original = false, preview = false), targetPx, false)
            }
        }.getOrNull()
    }
    val b = bmp
    if (b != null) {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size.dp),
        )
    } else {
        Box(Modifier.size(size.dp))
    }
}
