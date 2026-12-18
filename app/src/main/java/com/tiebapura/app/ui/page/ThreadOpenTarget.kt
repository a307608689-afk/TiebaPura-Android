package com.tiebapura.app.ui.page

/** 打开帖子详情的统一目标（列表卡回调升级：带吧名/吧 ID，详情顶栏首屏即可显示吧名） */
data class ThreadOpenTarget(
    val tid: Long,
    val forumName: String = "",
    val forumId: String = "",
    /** 指定楼层定位（F-131）：消息/分享进入时携带；批 3 支持 pid 或楼层号 */
    val targetPid: String = "",
    val targetFloor: Int = 0,
    /** 消息跳转（M5 B4）：`quote_pid`；非空表示来自楼中楼上下文的回复消息 */
    val focusSubPostId: String = "",
    /** 消息正文（楼中楼评论按 pid 未命中时的兜底匹配文本） */
    val highlightText: String = "",
    /** 消息发送者（楼中楼评论兜底匹配） */
    val notifyReplyerId: String = "",
    val notifyReplyerName: String = "",
)
