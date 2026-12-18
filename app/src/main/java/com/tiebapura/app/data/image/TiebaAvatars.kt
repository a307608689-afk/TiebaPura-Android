package com.tiebapura.app.data.image

import com.tiebapura.app.data.proto.PbUser

/**
 * 头像 URL 归一化（逐条对齐鸿蒙 `normalizeAvatar`）。
 *
 * 多源优先级：`new_icon_url` > `bimg_url` > `portrait_h` > `portrait`；
 * 形态归一：完整 URL（http→https）/ 协议相对（`//`）/ 绝对路径（补 tieba 域）/
 * hash（`tb.` 前缀或带点长串 → portraith 端点）/ 纯数字 uid（portrait 端点）/ 兜底按 uid 拼。
 *
 * 纪律：**头像档不做占位图识别**（200×200 灰阶头像会被误判为占位），调用方传 `allowPlaceholder = true`。
 */
object TiebaAvatars {

    private const val BASE = "https://tieba.baidu.com"

    /**
     * 头像统一走**小图端点** `sys/portrait`（约 100px / 20~30KB）。
     *
     * 实测 `sys/portraith`（380px）单张 **90~126KB**，而列表头像只显示 36~48dp，
     * 一屏 9 个头像就白扔近 1MB 带宽 —— 这也是「图慢」的重要来源。
     */
    private const val PORTRAITH = "https://himg.bdimg.com/sys/portrait/item/"
    private const val PORTRAIT = "https://tb.himg.baidu.com/sys/portrait/item/"

    fun normalize(user: PbUser?): String {
        if (user == null) return ""
        return normalizeSources(
            sources = listOf(user.newIconUrl, user.bimgUrl, user.portraith, user.portrait),
            id = user.id,
        )
    }

    /**
     * 通用多源归一化（JSON 作者记录用：`new_icon_url` / `avatar_url` / `bimg_url` / `avatar` /
     * `portrait_h` / `portrait`），字段名由调用方按协议取好传进来。
     */
    fun normalizeSources(sources: List<String>, id: Long): String {
        for (raw0 in sources) {
            val raw = clean(raw0)
            if (raw.isEmpty()) continue
            return when {
                raw.startsWith("http://") || raw.startsWith("https://") ->
                    raw.replace(Regex("^http://"), "https://")

                raw.startsWith("//") -> "https:$raw"
                raw.startsWith("/") -> BASE + raw
                raw.contains("portraith") || raw.startsWith("tb.") ||
                    (raw.contains('.') && raw.length > 15) -> PORTRAITH + raw

                raw.all { it.isDigit() } -> PORTRAIT + raw
                raw.length >= 16 -> PORTRAITH + raw
                raw.length >= 6 -> PORTRAIT + raw
                else -> continue
            }
        }
        // 终极兜底：按 uid 拼
        return if (id > 0) PORTRAIT + id else ""
    }

    private fun clean(raw0: String): String {
        val raw = raw0.trim().trim('"', '\'')
        return if (raw.isEmpty() || raw == "null" || raw == "undefined" || raw == "0") "" else raw
    }

    // ---------------------------------------------------------------- 吧头像

    private const val FORUM_FID_FALLBACK =
        "https://gsp0.baidu.com/5aAHeD3nKhI2p27jWwn0b8cqw1ZYqQ/uploads/forum/avatar/"

    /**
     * 吧头像归一化（对齐鸿蒙 `normalizeForumAvatar`）：
     * 完整 URL（http→https）/ `//` / `/path`（补 tieba 域）/ 长度>5 的 hash
     * （`tb.` 或含 `portraith` → himg.bdimg.com，否则 tb.himg.baidu.com）。
     */
    fun normalizeForum(raw0: String): String {
        val raw = clean(raw0)
        if (raw.isEmpty()) return ""
        return when {
            raw.startsWith("http://") || raw.startsWith("https://") ->
                raw.replace(Regex("^http://"), "https://")

            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> BASE + raw
            raw.length > 5 -> {
                val host = if (raw.startsWith("tb.") || raw.contains("portraith")) PORTRAITH else PORTRAIT
                host + raw
            }
            else -> ""
        }
    }

    /**
     * 吧头像取值（对齐鸿蒙 `extractForumAvatar`）：多源取一 → 归一化 → 都没有则按 fid 兜底。
     * [sources] 由调用方按协议字段传入（pb: avatar；JSON: avatar/forum_avatar/head_url/headPic/pic/img）。
     */
    fun forumAvatar(sources: List<String>, fid: Long): String {
        for (s in sources) {
            val normalized = normalizeForum(s)
            if (normalized.isNotEmpty()) return normalized
        }
        return if (fid > 0) "${FORUM_FID_FALLBACK}${fid}_small.jpg" else ""
    }
}
