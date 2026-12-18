package com.tiebapura.app.common

import java.text.Collator
import java.util.Locale

/**
 * 名称排序键工具（对齐鸿蒙 `Pinyin.ets` 的 compareByName）：
 * 英文取首字母、中文取拼音首字母，实现中英文按 A-Z 全局混排。
 * 零依赖：中文拼音段判断基于 zh-CN localeCompare（ICU collation），无需内置汉字表。
 */
object Pinyin {

    /** 拼音段代表字（GB2312 一级汉字按拼音分段的段首字，23 段：无 I/U/V） */
    private val SEGMENT_LEAD = arrayOf(
        "阿", "芭", "擦", "搭", "蛾", "发", "噶", "哈", "击", "喀", "垃", "妈",
        "拿", "哦", "啪", "期", "然", "撒", "塌", "挖", "昔", "压", "匝",
    )

    /** 与 SEGMENT_LEAD 对应的首字母 */
    private val SEGMENT_LETTER = arrayOf(
        "A", "B", "C", "D", "E", "F", "G", "H", "J", "K", "L", "M",
        "N", "O", "P", "Q", "R", "S", "T", "W", "X", "Y", "Z",
    )

    /** 无法取首字母的统一兜底键（恒排最后） */
    private const val FALLBACK_KEY = "#"

    /** Collator 非线程安全：每线程一份 */
    private val collator: ThreadLocal<Collator> = ThreadLocal.withInitial {
        Collator.getInstance(Locale.CHINA).apply { strength = Collator.TERTIARY }
    }

    private fun col(): Collator = collator.get()!!

    /** 单个汉字 → 拼音首字母（A-Z），按 zh-CN collation 二分定位拼音段 */
    private fun pinyinFirstLetterOf(hanzi: Char): String {
        val s = hanzi.toString()
        val c = col()
        if (c.compare(s, SEGMENT_LEAD[0]) < 0) return "A"
        if (c.compare(s, SEGMENT_LEAD[SEGMENT_LEAD.size - 1]) >= 0) return "Z"
        var lo = 0
        var hi = SEGMENT_LEAD.size - 1
        while (lo < hi) {
            val mid = (lo + hi) shr 1
            if (c.compare(s, SEGMENT_LEAD[mid]) >= 0) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        return SEGMENT_LETTER[lo - 1]
    }

    /**
     * 名称 → 排序首字母键：
     * - 英文开头 → 首字母大写（NBA吧 → N）
     * - 中文开头 → 拼音首字母（鬼灭之刃吧 → G）
     * - 数字/符号开头 → 跳过，取第一个字母/汉字的首字母
     * - 无法取到 → '#'
     */
    fun nameSortKey(name: String): String {
        for (ch in name) {
            val code = ch.code
            if (code in 48..57) continue
            if (code in 65..90) return ch.toString()
            if (code in 97..122) return (code - 32).toChar().toString()
            if (code in 0x4E00..0x9FA5) return pinyinFirstLetterOf(ch)
        }
        return FALLBACK_KEY
    }

    /**
     * 名称比较：主键=首字母（A-Z 全局混排），次键=完整名称 zh-CN 拼音序。
     * desc=true 倒序（主次键一起反转）。
     */
    fun compareByName(a: String, b: String, desc: Boolean = false): Int {
        val ka = nameSortKey(a)
        val kb = nameSortKey(b)
        val cmp: Int = when {
            ka == kb -> col().compare(a, b)
            ka == FALLBACK_KEY -> 1
            kb == FALLBACK_KEY -> -1
            else -> if (ka < kb) -1 else 1
        }
        return if (desc) -cmp else cmp
    }
}
