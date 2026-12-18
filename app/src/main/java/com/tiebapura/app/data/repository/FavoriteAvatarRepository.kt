package com.tiebapura.app.data.repository

import com.tiebapura.app.data.image.TiebaAvatars

/**
 * 收藏夹吧头像解析（对齐鸿蒙 `TiebaService.fetchForumAvatarByName`）：
 * 1. 已关注吧缓存（零网络，直接拿头像 + fid 兜底）；
 * 2. 全站搜吧 `/mo/q/search/forum`（游客态）：exactMatch 或 fuzzyMatch 精确名匹配。
 * 返回归一化后的头像 URL；查不到返回空串（调用方显示首字兜底）。
 */
class FavoriteAvatarRepository {

    private val searchRepo = ForumSearchRepository()

    suspend fun fetchForumAvatar(forumName: String): String {
        if (forumName.isEmpty()) return ""
        runCatching {
            val hit = FollowForumCache.load(allowStale = true)?.firstOrNull { it.forumName == forumName }
            if (hit != null) {
                val url = TiebaAvatars.forumAvatar(
                    sources = listOf(hit.avatar),
                    fid = hit.forumId.toLongOrNull() ?: 0L,
                )
                if (url.isNotEmpty()) return url
            }
        }
        runCatching {
            val res = searchRepo.searchForum(forumName, 1, 5)
            val exact = res.exact?.takeIf { it.forumName == forumName && it.avatar.isNotEmpty() }
            val hit = exact ?: res.list.firstOrNull { it.forumName == forumName && it.avatar.isNotEmpty() }
            if (hit != null) {
                val url = TiebaAvatars.forumAvatar(
                    sources = listOf(hit.avatar),
                    fid = hit.forumId.toLongOrNull() ?: 0L,
                )
                if (url.isNotEmpty()) return url
            }
        }
        return ""
    }
}
