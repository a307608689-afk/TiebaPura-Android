package com.tiebapura.app.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/** 预览宿主（决定 morph 源/返回滚动基线） */
enum class MorphHost { DETAIL, WALL, ALBUM, SUBPOST, FEED }

/** 一镜到底阶段（对齐 Inkvol ReaderOpenPhase） */
enum class MorphPhase { Idle, Preparing, Opening, Visible, Closing }

/** 窗口坐标矩形（morph 源/目标共用） */
data class PreviewRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    fun lerpTo(other: PreviewRect, fraction: Float): PreviewRect {
        val t = fraction.coerceIn(0f, 1f)
        return PreviewRect(
            left = left + (other.left - left) * t,
            top = top + (other.top - top) * t,
            width = width + (other.width - width) * t,
            height = height + (other.height - height) * t,
        )
    }
}

/** 预览流式补页上下文（对齐鸿蒙 ImagePreview：滑到已加载图片末尾时拉后续楼层页并追加图片） */
data class PreviewStreamContext(
    val tid: Long,
    val sortType: Int,
    val seeLz: Boolean,
    val forumId: Long,
    val loadedPage: Int,
    val totalPage: Int,
    val maxExtraPages: Int = 5,
)

/** 一次预览会话（多图 pager / 单张） */
data class PreviewSession(
    val images: List<String>,
    val origins: List<String> = emptyList(),
    val startIndex: Int = 0,
    val host: MorphHost = MorphHost.DETAIL,
    val singlePreview: Boolean = false,
    /** 源格子所属 owner（主楼 "main" / 楼层 floorId / 楼中楼 commentId / 图墙 "wall" / 相册卡 "album"） */
    val ownerId: String = "",
    val title: String = "",
    /**
     * 跨楼层预览（主楼 + 已加载楼层图片合并为一个 pager）时，每个全局下标对应的来源 ownerId；
     * 空 = 全部属于 [ownerId]（楼中楼/图墙/单楼层场景）。
     */
    val anchorOwners: List<String> = emptyList(),
    /** 每个全局下标在来源 owner 内的局部下标；空 = 直接用全局下标 */
    val anchorIndices: List<Int> = emptyList(),
    /** 流式补页上下文（null = 不补页，如楼中楼单张/图墙） */
    val stream: PreviewStreamContext? = null,
    /** 列表卡直开预览用：与 [images] 同序的宫格显示源（缩略档），供打开时取已缓存位图做飞行层 */
    val thumbUrls: List<String> = emptyList(),
) {
    fun anchorOwnerOf(index: Int): String = anchorOwners.getOrNull(index) ?: ownerId
    fun anchorIndexInOwner(index: Int): Int = anchorIndices.getOrNull(index) ?: index
}

/**
 * 一镜到底状态机（进程级单例，旋转/分屏不丢）。
 *
 * 蓝本：Inkvol `ReaderOpenController`（五阶段 + 源/目标矩形 + closingHold + 生命周期判据）。
 * 本软件裁剪：去掉书源/PageLoader/阅读器快照；多图 pager 用 [currentIndex] 决定返回源格。
 */
object PreviewMorphController {

    var phase by mutableStateOf(MorphPhase.Idle)
        private set
    var sourceRect by mutableStateOf<PreviewRect?>(null)
        private set
    var targetRect by mutableStateOf<PreviewRect?>(null)
        private set
    var currentIndex by mutableStateOf(0)

    /** 当前页图片信息（跨楼层/流式补页时下标不再能直接映射锚点，由预览层实时回报给宿主关闭用） */
    var currentUrl by mutableStateOf("")
    var currentAnchorOwner by mutableStateOf("")
    var currentAnchorIndex by mutableStateOf(-1)
    var host by mutableStateOf(MorphHost.DETAIL)
        private set
    var keyPrefix by mutableStateOf("")
        private set
    var contentReady by mutableStateOf(false)
    var closingHold by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var generation by mutableStateOf(0)
        private set

    /** 源格子矩形注册表：key → 窗口矩形 + 该格当前显示的位图（onGloballyPositioned 实时回报） */
    private data class Anchor(val rect: PreviewRect, val bitmap: android.graphics.Bitmap?)
    private val anchors = HashMap<String, Anchor>()

    fun anchorKey(host: MorphHost, ownerId: String, index: Int): String =
        "dtgu_${host.name}_${ownerId}_$index"

    fun reportAnchor(key: String, rect: Rect, bitmap: android.graphics.Bitmap? = null) {
        anchors[key] = Anchor(PreviewRect(rect.left, rect.top, rect.width, rect.height), bitmap)
    }

    /** 格子移出组合（滚出视口/卸载）时移除锚点，避免关闭 morph 飞向过期坐标 */
    fun clearAnchor(key: String) {
        anchors.remove(key)
    }

    fun anchorOf(host: MorphHost, ownerId: String, index: Int): PreviewRect? =
        anchors[anchorKey(host, ownerId, index)]?.rect

    /** 锚点格当前显示的位图（开关 morph 与格子同源，保证交接帧逐像素一致） */
    fun bitmapOf(host: MorphHost, ownerId: String, index: Int): android.graphics.Bitmap? =
        anchors[anchorKey(host, ownerId, index)]?.bitmap

    /** 按会话的「全局下标 → 来源 owner + 局部下标」映射取锚点（跨楼层预览关闭用） */
    fun anchorOfSession(session: PreviewSession, index: Int): PreviewRect? =
        anchorOf(session.host, session.anchorOwnerOf(index), session.anchorIndexInOwner(index))

    fun bitmapOfSession(session: PreviewSession, index: Int): android.graphics.Bitmap? =
        bitmapOf(session.host, session.anchorOwnerOf(index), session.anchorIndexInOwner(index))

    fun anchorOfRaw(key: String): PreviewRect? = anchors[key]?.rect

    fun clearAnchors(prefix: String) {
        val it = anchors.entries.iterator()
        while (it.hasNext()) {
            if (it.next().key.startsWith(prefix)) it.remove()
        }
    }

    fun beginOpen(session: PreviewSession, source: PreviewRect?, target: PreviewRect?) {
        generation++
        host = session.host
        keyPrefix = session.ownerId
        currentIndex = session.startIndex
        currentUrl = session.images.getOrNull(session.startIndex).orEmpty()
        currentAnchorOwner = session.anchorOwnerOf(session.startIndex)
        currentAnchorIndex = session.anchorIndexInOwner(session.startIndex)
        sourceRect = source
        targetRect = target
        contentReady = false
        closingHold = false
        progress = 0f
        phase = if (source != null && target != null) MorphPhase.Opening else MorphPhase.Preparing
    }

    fun markVisible() {
        phase = MorphPhase.Visible
        progress = 1f
    }

    fun setTarget(rect: PreviewRect) {
        targetRect = rect
    }

    fun markContentReady() {
        contentReady = true
    }

    fun beginClose(source: PreviewRect?) {
        generation++
        sourceRect = source
        closingHold = source == null
        phase = MorphPhase.Closing
    }

    fun releaseClosingHold(source: PreviewRect?) {
        if (source != null) sourceRect = source
        closingHold = false
    }

    fun finishClose() {
        phase = MorphPhase.Idle
        progress = 0f
        sourceRect = null
        targetRect = null
        contentReady = false
        closingHold = false
    }

    fun cancel() {
        generation++
        finishClose()
    }

    fun isActive(): Boolean = phase != MorphPhase.Idle
}
