package com.tiebapura.app.ui.page

/**
 * 作者入口桥（M5 B3a，F-134）：
 * 详情页 / 楼中楼详情页在组合期把自己的 `onOpenUserProfile` 注册进来，
 * 卡片内头像 / 昵称点击时调用；页面销毁时清空。
 *
 * 用普通对象而非 CompositionLocal：这些私有卡片组件分散在两个大文件里，
 * 走注册表可以零签名改动地接通入口，不改任何卡片函数参数。
 */
object UserProfileEntry {
    /** 帖子详情页（主楼 / 楼层 / 楼中楼评论作者） */
    var detailHandler: ((userId: String, userName: String) -> Unit)? = null

    /** 楼中楼详情页（父楼层 / 评论作者） */
    var subPostHandler: ((userId: String, userName: String) -> Unit)? = null
}
