package com.tiebapura.app.data.image

/**
 * 贴吧 CDN 尺寸改写（**实测有效**）。
 *
 * 2026-12 用 curl 对同一张图只改 `w%3D` 复测：
 * ```
 * w=960 → 960×1543  158 KB
 * w=720 → 720×1157  103 KB
 * w=580 → 580×932    75 KB
 * w=480 → 480×771    55 KB
 * w=360 → 360×578    35 KB
 * w=240 → 240×386    18 KB
 * ```
 * 每一档返回的都是**等比缩放的真正图片**，不是「贴」字占位图。
 * 早先「改 w 会拿到占位图」的结论不成立（当时大概连 `q%3D` 一起改了，或用的是老域）。
 *
 * 因此列表图可以按**实际显示宽度**取档：
 * - 宫格（格子 20~120dp）→ 240 / 360 档，单张 18~35KB；
 * - 单图卡（卡宽 100~400dp）→ 360 / 480 / 720 档；
 * - 详情页 / 预览仍走 960 或原图。
 *
 * 一屏 36 张从 3~5MB 降到 0.6~1.2MB，是「宫格秒出」最直接的一刀。
 */
object ImageUrlResizer {

    /** CDN 宽度参数形如 `w%3D960%3Bq%3D60`（`%3B` 是 `;` 的转义） */
    private val W_PARAM = Regex("""w%3D(\d+)""")

    /** 可用档位（升序）。只降不升，避免把 240 的图放大成 960。 */
    private val BUCKETS = intArrayOf(240, 360, 480, 580, 720, 960)

    /** URL 自带的宽度档位（`w%3D`）；没有该参数返回 0（原图/头像） */
    fun widthOf(url: String): Int = W_PARAM.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

    /**
     * 按目标显示宽度改写 URL 的 `w%3D` 参数。
     *
     * - `targetWidthPx <= 0`（调用方不关心）→ 原样返回；
     * - URL 没有 `w%3D`（原图/头像）→ 原样返回；
     * - 目标档位不小于当前档位 → 原样返回（不放大）。
     */
    fun resize(url: String, targetWidthPx: Int): String {
        if (targetWidthPx <= 0) return url
        val m = W_PARAM.find(url) ?: return url
        val current = m.groupValues[1].toIntOrNull() ?: return url
        val target = pickBucket(targetWidthPx)
        if (target >= current) return url
        return url.replaceRange(m.range, "w%3D$target")
    }

    /** 取**不小于**目标宽度的最小档（宁可略大，也不要放大发糊） */
    private fun pickBucket(px: Int): Int {
        for (b in BUCKETS) if (b >= px) return b
        return BUCKETS.last()
    }
}
