package com.tiebapura.app.ui.page

import com.tiebapura.app.data.model.FloorItem
import com.tiebapura.app.data.model.PostDetail

/**
 * 帖子详情会话保持（F-135 返回态）：同帖重进 / 后续楼中楼返回时恢复内容与滚动位置。
 * 只保留最近一帖（按 tid 校验，换帖自动失效）。
 */
object ThreadDetailSession {
    var tid: Long = 0L
    var detail: PostDetail? = null
    var floors: List<FloorItem> = emptyList()
    var page: Int = 1
    var hasMore: Boolean = false
    var sortType: Int = 0
    var seeLz: Boolean = false

    var singleIndex: Int = 0
    var singleOffset: Int = 0
    var portraitIndex: Int = 0
    var portraitOffset: Int = 0
    var leftIndex: Int = 0
    var leftOffset: Int = 0
    var rightIndex: Int = 0
    var rightOffset: Int = 0

    fun reset(newTid: Long) {
        if (tid == newTid && detail != null) return
        clear()
        tid = newTid
    }

    /** 换号 / 登出：整段清空（详情带点赞/收藏态，不能跨号复用） */
    fun clear() {
        tid = 0L
        detail = null
        floors = emptyList()
        page = 1
        hasMore = false
        sortType = 0
        seeLz = false
        singleIndex = 0
        singleOffset = 0
        portraitIndex = 0
        portraitOffset = 0
        leftIndex = 0
        leftOffset = 0
        rightIndex = 0
        rightOffset = 0
    }

    fun save(
        newTid: Long,
        newDetail: PostDetail?,
        newFloors: List<FloorItem>,
        newPage: Int,
        newHasMore: Boolean,
        newSort: Int,
        newSeeLz: Boolean,
        sIndex: Int,
        sOffset: Int,
        pIndex: Int,
        pOffset: Int,
        lIndex: Int,
        lOffset: Int,
        rIndex: Int,
        rOffset: Int,
    ) {
        if (newDetail == null) return
        tid = newTid
        detail = newDetail
        floors = newFloors
        page = newPage
        hasMore = newHasMore
        sortType = newSort
        seeLz = newSeeLz
        singleIndex = sIndex
        singleOffset = sOffset
        portraitIndex = pIndex
        portraitOffset = pOffset
        leftIndex = lIndex
        leftOffset = lOffset
        rightIndex = rIndex
        rightOffset = rOffset
    }
}
