package com.tiebapura.app.data.net

/**
 * 网络常量（对应鸿蒙 `Constants.ets` / `TiebaService.ets` 顶部常量）。
 *
 * 纪律：端点与密钥只在这里出现一次；调用点禁止拼 URL 字符串。
 */
object TiebaNet {

    const val BASE = "https://tieba.baidu.com"

    /** PC 网页「全站搜索」签名密钥（参数按 key 升序拼 key=value... 后追加密钥取小写 MD5） */
    const val SEARCH_PC_SECRET = "36770b1f34c9bbf2e7d1a99d2b82fa9e"

    /**
     * 全站搜索排序参数 st（aiotieba GlobalSearchSortType）：
     * 0 = 最早发帖 / 2 = 最相关 / 5 = 最新发帖；服务端只认这三个值。
     * 搜贴端点严格按该枚举过滤，传非法值会返回空 post_list。搜吧 / 搜人忽略该值。
     */
    const val SEARCH_SORT_THREAD = "5"
    const val SEARCH_SORT_DEFAULT = "1"

    const val UA_MOBILE_WEB =
        "Mozilla/5.0 (Linux; Android 12; HarmonyOS) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Mobile Safari/537.36"

    const val UA_APP_22 = "bdtb for Android 22.15.1.1"
}
