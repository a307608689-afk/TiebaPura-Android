package com.tiebapura.app.data.repository

import com.tiebapura.app.data.model.ContentFragment
import com.tiebapura.app.data.model.EmojiPanelEntry
import com.tiebapura.app.data.model.FragmentType

/**
 * 贴吧表情目录（对齐鸿蒙 `TiebaService` 的 EMOJI_NAME_TO_ID / EMOJI_ID_TO_NAME /
 * EMOTICON_DIR_MAP / resolveCFieldEmojiUrl / humanizeEmojiAlt / splitTextWithInlineEmojis）。
 *
 * 源码实测：黄豆表情 122 个（ID 1~50、66~137）；「17 系列」是 17 个表情文件名前缀的目录/扩展名映射。
 */
object EmojiCatalog {

    private const val EMOJI_CDN_PRIMARY = "https://tb2.bdstatic.com/tb/editor/images"
    private const val EMOJI_CDN_HD = "https://cdn.jsdelivr.net/gh/microlong666/tieba_mobile_emotions"

    private val EMOJI_NAME_TO_ID: Map<String, String> = linkedMapOf(
        "呵呵" to "1", "哈哈" to "2", "吐舌" to "3", "啊" to "4", "酷" to "5",
        "怒" to "6", "开心" to "7", "汗" to "8", "泪" to "9", "黑线" to "10",
        "鄙视" to "11", "不高兴" to "12", "真棒" to "13", "钱" to "14", "疑问" to "15",
        "阴险" to "16", "吐" to "17", "咦" to "18", "委屈" to "19", "花心" to "20",
        "呼~" to "21", "笑眼" to "22", "冷" to "23", "太开心" to "24", "滑稽" to "25",
        "勉强" to "26", "狂汗" to "27", "乖" to "28", "睡觉" to "29", "惊哭" to "30",
        "升起" to "31", "惊讶" to "32", "喷" to "33", "爱心" to "34", "心碎" to "35",
        "玫瑰" to "36", "礼物" to "37", "彩虹" to "38", "星星月亮" to "39", "太阳" to "40",
        "钱币" to "41", "灯泡" to "42", "茶杯" to "43", "蛋糕" to "44", "音乐" to "45",
        "haha" to "46", "胜利" to "47", "大拇指" to "48", "弱" to "49", "OK" to "50",
        "小乖" to "66", "捂嘴笑" to "67", "你懂的" to "68", "what" to "69", "酸爽" to "70",
        "呀咩爹" to "71", "笑尿" to "72", "挖鼻" to "73", "犀利" to "74", "小红脸" to "75",
        "懒得理" to "76", "沙发" to "77", "手纸" to "78", "香蕉" to "79", "便便" to "80",
        "药丸" to "81", "红领巾" to "82", "蜡烛" to "83", "三道杠" to "84",
        "暗中观察" to "85", "吃瓜" to "86", "喝酒" to "87", "嘿嘿嘿" to "88", "噗" to "89",
        "困成狗" to "90", "微微一笑" to "91", "托腮" to "92", "摊手" to "93", "柯基暗中观察" to "94",
        "欢呼" to "95", "炸药" to "96", "突然兴奋" to "97", "紧张" to "98", "黑头瞪眼" to "99",
        "黑头高兴" to "100", "不跟丑人说话" to "101", "么么哒" to "102", "亲亲才能起来" to "103",
        "伦家只是宝宝" to "104", "你是我的人" to "105", "假装看不见" to "106", "单身等撩" to "107",
        "吓到宝宝了" to "108", "哈哈哈" to "109", "嗯嗯" to "110", "好幸福" to "111", "宝宝不开心" to "112",
        "小姐姐别走" to "113", "小姐姐在吗" to "114", "小姐姐来啦" to "115", "小姐姐来玩呀" to "116",
        "我养你" to "117", "我是不会骗你的" to "118", "扎心了" to "119", "无聊" to "120",
        "月亮代表我的心" to "121", "来追我呀" to "122", "爱你的形状" to "123", "白眼" to "124",
        "奥特曼" to "125", "不听" to "126", "干饭" to "127", "望远镜" to "128", "菜狗" to "129",
        "老虎" to "130", "嗷呜" to "131", "烟花" to "132", "香槟" to "133",
        "文字啊" to "134", "文字对" to "135", "鼠1" to "136", "鼠2" to "137",
    )

    private val EMOJI_ID_TO_NAME: Map<String, String> = EMOJI_NAME_TO_ID.entries.associate { (k, v) -> v to k }

    private val EMOTICON_DIR_MAP: Map<String, Pair<String, String>> = mapOf(
        "image_emoticon" to ("client" to "png"),
        "bearchildren_" to ("bearchildren" to "gif"),
        "tiexing_" to ("tiexing" to "gif"),
        "ali_" to ("ali" to "gif"),
        "llb_" to ("luoluobu" to "gif"),
        "b_" to ("qpx_n" to "gif"),
        "xyj_" to ("xyj" to "gif"),
        "ltn_" to ("lt" to "gif"),
        "bfmn_" to ("bfmn" to "gif"),
        "pczxh_" to ("zxh" to "gif"),
        "t_" to ("tsj" to "gif"),
        "wdj_" to ("wdj" to "png"),
        "lxs_" to ("lxs" to "gif"),
        "B_" to ("bobo" to "gif"),
        "yz_" to ("shadow" to "gif"),
        "w_" to ("ldw" to "gif"),
        "10th_" to ("10th" to "gif"),
    )

    private val EMOTICON_PREFIX_ORDER: List<String> = listOf(
        "bearchildren_", "pczxh_", "10th_", "tiexing_", "image_emoticon",
        "bfmn_", "ltn_", "llb_", "xyj_", "wdj_", "lxs_", "ali_",
        "yz_", "t_", "B_", "b_", "w_",
    )

    fun nameToId(name: String): String? = EMOJI_NAME_TO_ID[name]

    /** 回复面板黄豆全集（源码实测 122 个；发送编码 `#(中文名)`） */
    fun emojiPanelEntries(): List<EmojiPanelEntry> =
        EMOJI_NAME_TO_ID.entries.mapNotNull { (name, id) ->
            val url = resolveCFieldEmojiUrl("image_emoticon$id")
            if (url.isNotEmpty()) EmojiPanelEntry(name, url) else null
        }

    fun emojiUrlOfName(name: String): String {
        val id = EMOJI_NAME_TO_ID[name] ?: return ""
        return resolveCFieldEmojiUrl("image_emoticon$id")
    }

    fun isEmoticonFileName(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        for (prefix in EMOTICON_PREFIX_ORDER) {
            if (trimmed.startsWith(prefix)) return true
        }
        return trimmed.all { it.code in 0x21..0x7e } && (trimmed.contains('.') || trimmed.contains('_'))
    }

    /** 表情文件名标识（如 image_emoticon25 / bearchildren_1）→ CDN URL；高清源分流对齐源码 */
    fun resolveCFieldEmojiUrl(c: String): String {
        val name = c.trim()
        if (name.isEmpty()) return ""
        for (prefix in EMOTICON_PREFIX_ORDER) {
            if (!name.startsWith(prefix)) continue
            val (dir, ext) = EMOTICON_DIR_MAP[prefix] ?: continue
            val base = if (name.endsWith(".$ext")) name.substring(0, name.length - ext.length - 1) else name
            if (prefix == "image_emoticon") {
                val idStr = base.substring("image_emoticon".length)
                val id = if (idStr.isEmpty()) 1 else idStr.toIntOrNull()
                if (id != null && id >= 1 && (id <= 50 || id in 62..124)) {
                    val hdFile = if (id == 1) "image_emoticon" else "image_emoticon$id"
                    return "$EMOJI_CDN_HD/$hdFile.png"
                }
            }
            return "$EMOJI_CDN_PRIMARY/$dir/$base.$ext"
        }
        if (isEmoticonFileName(name)) {
            return "$EMOJI_CDN_PRIMARY/client/$name.png"
        }
        return ""
    }

    /** 纯文本表情（[滑稽] / #(滑稽) / 裸文件名 image_emoticonXX）→ CDN URL */
    fun resolveTextEmojiUrl(text: String): String {
        var name = text.trim()
        if (name.isEmpty()) return ""
        if (name.startsWith("#(") && name.endsWith(")")) {
            name = name.substring(2, name.length - 1)
        } else if (name.startsWith("[") && name.endsWith("]")) {
            name = name.substring(1, name.length - 1)
        } else if (isEmoticonFileName(name)) {
            return resolveCFieldEmojiUrl(name)
        }
        if (name.isEmpty()) return ""
        val id = EMOJI_NAME_TO_ID[name] ?: return ""
        return resolveCFieldEmojiUrl("image_emoticon$id")
    }

    /** 表情显示文本人性化：绝不显示 image_emoticonXXX 裸文件名 */
    fun humanizeEmojiAlt(raw0: String, cField0: String): String {
        val raw = raw0.trim()
        val c = cField0.trim()
        if (c.isEmpty() && raw.isEmpty()) return ""
        if (c.startsWith("image_emoticon")) {
            var id = c.substring("image_emoticon".length)
            if (id.endsWith(".png")) id = id.substring(0, id.length - 4)
            EMOJI_ID_TO_NAME[id]?.let { return "[$it]" }
        }
        if (raw.startsWith("image_emoticon")) {
            var id = raw.substring("image_emoticon".length)
            if (id.endsWith(".png")) id = id.substring(0, id.length - 4)
            EMOJI_ID_TO_NAME[id]?.let { return "[$it]" }
        }
        if (raw.startsWith("#(") && raw.endsWith(")")) {
            return "[${raw.substring(2, raw.length - 1)}]"
        }
        if (raw.startsWith("[") && raw.endsWith("]") && raw.length > 2) return raw
        if (raw.isNotEmpty() && EMOJI_NAME_TO_ID.containsKey(raw)) return "[$raw]"
        if (c.isNotEmpty() && !isEmoticonFileName(c)) {
            return if (c.startsWith("[") && c.endsWith("]")) c else "[$c]"
        }
        return raw
    }

    private val INLINE_EMOJI_REGEX = Regex("#\\(([^)]+)\\)|\\[([^\\]]+)\\]")

    /** 把旧版/网页端纯文本里的 `#(名)` / `[名]` 拆成 TEXT/EMOJI 混合片段 */
    fun splitTextWithInlineEmojis(text: String): List<ContentFragment> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<ContentFragment>()
        var cursor = 0
        for (m in INLINE_EMOJI_REGEX.findAll(text)) {
            val name = (m.groupValues[1].ifEmpty { m.groupValues[2] }).trim()
            val url = resolveTextEmojiUrl(name)
            if (url.isEmpty()) continue
            if (m.range.first > cursor) {
                out.add(ContentFragment(FragmentType.TEXT, text = text.substring(cursor, m.range.first)))
            }
            out.add(ContentFragment(FragmentType.EMOJI, text = "[$name]", imageUrl = url))
            cursor = m.range.last + 1
        }
        if (cursor == 0) return listOf(ContentFragment(FragmentType.TEXT, text = text))
        if (cursor < text.length) {
            out.add(ContentFragment(FragmentType.TEXT, text = text.substring(cursor)))
        }
        return out
    }
}
