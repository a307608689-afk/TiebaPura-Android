package com.tiebapura.app.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 全站设置存储（对齐鸿蒙 `UsageHabitsManager` + `FontSizeManager` 的键语义与默认值）。
 *
 * 纪律：**页面不许直接写 SharedPreferences**，一律走这里；
 * 新增设置项 = 在这里加一对 getter/setter（键名与鸿蒙同名，便于对照）。
 *
 * B0 对齐（2026-12-16）：
 * - 默认值：`immersive_read` 默认 **false**；`image_original_wifi` 默认 **true**（与鸿蒙一致）；
 * - 键/值格式：`diag_enabled`(Boolean) / `diag_level`("0" 标准 / "1" 详细) /
 *   `column_mode`(Int 0/1/2) / `forum_default_sort`(Int 0 热门 / 1 最新)；
 * - [init] 内自动把旧版键值（`diag_log_*`、字符串列数、`hot/latest`）迁移到新格式，幂等可重复执行。
 */
object SettingsStore {

    private const val PREF = "tp_settings"

    // ---- 键（与鸿蒙 Constants.CACHE_KEY 同名） ----
    private const val KEY_ONLY_FOLLOW = "home_only_follow"
    private const val KEY_FORUM_SORT = "forum_default_sort"
    private const val KEY_IMAGE_ORIGINAL = "image_original"
    private const val KEY_IMAGE_ORIGINAL_WIFI = "image_original_wifi"
    private const val KEY_REPLY_NOTICE_OFF = "reply_notice_off"
    private const val KEY_REPLY_INTERVAL = "reply_send_interval"
    private const val KEY_AUTO_ROTATE = "auto_rotate"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_FOLLOW_SYSTEM_DARK = "follow_system_dark"
    private const val KEY_COLUMN_MODE = "column_mode"
    private const val KEY_IMMERSIVE_READ = "immersive_read"
    private const val KEY_IMMERSIVE_READ_EXTRA = "immersive_read_extra"
    private const val KEY_FONT_SIZE_LEVEL = "font_size_level"
    private const val KEY_AUTO_SIGN_SLOW = "auto_sign_slow_mode"
    private const val KEY_AUTO_SIGN_OFFICIAL = "auto_sign_use_official"
    private const val KEY_DIAG_ENABLED = "diag_enabled"
    private const val KEY_DIAG_LEVEL = "diag_level"
    private const val KEY_DIAG_LAST_EXPORT = "diag_last_export"
    private const val KEY_DIAG_CRASH_PENDING = "diag_crash_pending_ts"
    private const val KEY_FOLLOW_SORT = "follow_forum_sort"
    private const val KEY_PINNED_FORUMS = "pin_follow_forum"
    private const val KEY_HINT_GOOD_LP = "hint_good_longpress"
    /** 「最新」档子排序模式：0 = 按回复时间 / 1 = 按发帖时间（鸿蒙 CACHE_KEY.LATEST_SORT_MODE 同名） */
    private const val KEY_LATEST_SORT_MODE = "tieba_latest_sort_mode"
    /** 平板/折叠展开「帖子回复单列」（个性化页，默认关；开：回复区单列 + 横屏分栏五五开） */
    private const val KEY_TABLET_REPLY_SINGLE = "tablet_reply_single_column"

    // ---- B0 旧键（仅迁移用） ----
    private const val LEGACY_DIAG_ENABLED = "diag_log_enabled"
    private const val LEGACY_DIAG_LEVEL = "diag_log_level"

    // ---- M5 新增键（引导 / 隐私 / 个人内容 / 关注列表 / 黑名单） ----
    private const val KEY_ONBOARDING_DONE = "tieba_onboarding_done"
    private const val KEY_PRIVACY_AGREED = "tieba_privacy_agreed"
    private const val KEY_USER_POSTS_SORT = "user_posts_sort"
    private const val KEY_FOLLOW_LIST_SORT = "follow_list_sort"
    private const val KEY_FOLLOW_LIST_MODE = "follow_list_mode"
    private const val KEY_BLACKLIST_SORT = "blacklist_sort"
    private const val KEY_BLACKLIST_PERM = "blacklist_perm"

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs = sp
        migrateLegacy(sp)
    }

    /**
     * 旧版键/值格式迁移（幂等）：
     * - `diag_log_enabled` → `diag_enabled`；`diag_log_level`("detail"/"standard") → `diag_level`("1"/"0")；
     * - `column_mode` 旧字符串 `auto/2x3/3x4` → Int `0/1/2`；
     * - `forum_default_sort` 旧字符串 `hot/latest` → Int `0/1`。
     */
    private fun migrateLegacy(sp: SharedPreferences) {
        val all = sp.all
        val e = sp.edit()
        var dirty = false
        if (all.containsKey(LEGACY_DIAG_ENABLED)) {
            (all[LEGACY_DIAG_ENABLED] as? Boolean)?.let { if (!all.containsKey(KEY_DIAG_ENABLED)) e.putBoolean(KEY_DIAG_ENABLED, it) }
            e.remove(LEGACY_DIAG_ENABLED); dirty = true
        }
        if (all.containsKey(LEGACY_DIAG_LEVEL)) {
            val v = all[LEGACY_DIAG_LEVEL] as? String
            if (!all.containsKey(KEY_DIAG_LEVEL)) e.putString(KEY_DIAG_LEVEL, if (v == "detail") "1" else "0")
            e.remove(LEGACY_DIAG_LEVEL); dirty = true
        }
        (all[KEY_COLUMN_MODE] as? String)?.let { s ->
            val n = when (s) {
                "2x3" -> 1
                "3x4" -> 2
                else -> 0
            }
            e.putInt(KEY_COLUMN_MODE, n)
            dirty = true
        }
        (all[KEY_FORUM_SORT] as? String)?.let { s ->
            e.putInt(KEY_FORUM_SORT, if (s == "latest") 1 else 0)
            dirty = true
        }
        if (dirty) e.apply()
    }

    private fun p(): SharedPreferences? = prefs

    // ---- 首页 ----

    /** 鸿蒙 `HOME_ONLY_FOLLOW`：开启后「推荐」只推关注吧的帖子 */
    fun onlyFollowForums(): Boolean = p()?.getBoolean(KEY_ONLY_FOLLOW, false) ?: false
    fun setOnlyFollowForums(enabled: Boolean) {
        p()?.edit()?.putBoolean(KEY_ONLY_FOLLOW, enabled)?.apply()
        diagUiSet("onlyFollowForums", if (enabled) 1 else 0)
    }

    // ---- 使用习惯 ----

    /** 吧主页默认进入：0 = 热门（默认）/ 1 = 最新（鸿蒙 `FORUM_DEFAULT_SORT`，数值口径） */
    fun forumDefaultSort(): Int = p()?.getInt(KEY_FORUM_SORT, 0) ?: 0
    fun setForumDefaultSort(mode: Int) {
        val v = if (mode == 1) 1 else 0
        p()?.edit()?.putInt(KEY_FORUM_SORT, v)?.apply()
        diagUiSet("forumDefaultSort", v)
    }

    fun imageOriginal(): Boolean = p()?.getBoolean(KEY_IMAGE_ORIGINAL, false) ?: false
    fun setImageOriginal(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_IMAGE_ORIGINAL, v)?.apply()
        diagUiSet("imageOriginal", if (v) 1 else 0)
    }

    /** 仅 WiFi 下显示原图：鸿蒙默认**开**（保守省流量），仅主开关开启时显示 */
    fun imageOriginalWifiOnly(): Boolean = p()?.getBoolean(KEY_IMAGE_ORIGINAL_WIFI, true) ?: true
    fun setImageOriginalWifiOnly(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_IMAGE_ORIGINAL_WIFI, v)?.apply()
        diagUiSet("imageOriginalWifiOnly", if (v) 1 else 0)
    }

    /** **反向键**：true = 关闭提醒（鸿蒙 `REPLY_NOTICE_OFF` 语义一致） */
    fun replyNoticeOff(): Boolean = p()?.getBoolean(KEY_REPLY_NOTICE_OFF, false) ?: false
    fun setReplyNoticeOff(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_REPLY_NOTICE_OFF, v)?.apply()
        diagUiSet("replyNoticeOff", if (v) 1 else 0)
    }

    /** 回复间隔秒数：8（默认）/ 15 / 0（关闭） */
    fun replyIntervalSeconds(): Int = p()?.getInt(KEY_REPLY_INTERVAL, 8) ?: 8
    fun setReplyIntervalSeconds(v: Int) {
        p()?.edit()?.putInt(KEY_REPLY_INTERVAL, v)?.apply()
        diagUiSet("replyIntervalSeconds", v)
    }

    /** 是否允许自动旋转（默认 true；开启「关闭自动旋转」后为 false） */
    fun autoRotate(): Boolean = p()?.getBoolean(KEY_AUTO_ROTATE, true) ?: true
    fun setAutoRotate(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_AUTO_ROTATE, v)?.apply()
        diagUiSet("autoRotate", if (v) 1 else 0)
    }

    // ---- 个性化 ----

    fun darkMode(): Boolean = p()?.getBoolean(KEY_DARK_MODE, false) ?: false
    fun setDarkMode(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_DARK_MODE, v)?.apply()
        diagUiSet("darkMode", if (v) 1 else 0)
    }

    fun followSystemDark(): Boolean = p()?.getBoolean(KEY_FOLLOW_SYSTEM_DARK, true) ?: true
    fun setFollowSystemDark(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_FOLLOW_SYSTEM_DARK, v)?.apply()
        diagUiSet("followSystemDark", if (v) 1 else 0)
    }

    /** 列数：0 = 默认（自动）/ 1 = 竖二横三 / 2 = 竖三横四（鸿蒙数值口径） */
    fun columnMode(): Int = p()?.getInt(KEY_COLUMN_MODE, 0) ?: 0
    fun setColumnMode(v: Int) {
        val n = if (v in 0..2) v else 0
        p()?.edit()?.putInt(KEY_COLUMN_MODE, n)?.apply()
        diagUiSet("columnMode", n)
    }

    /**
     * 「列数调整」覆盖档（0 自动 / 1 竖二横三 / 2 竖三横四），ThreadList 等列数消费用。
     * 上游语义：仅大屏形态生效（pageWidth ≥ 600 闸门由消费方判），手机档不受影响。
     */
    fun columnModeOverride(): Int = columnMode()

    /** F-055 精选长按提示：设备级只弹一次 */
    fun goodLongpressHintShown(): Boolean = p()?.getBoolean(KEY_HINT_GOOD_LP, false) ?: false
    fun setGoodLongpressHintShown() = p()?.edit()?.putBoolean(KEY_HINT_GOOD_LP, true)?.apply()

    /**
     * 吧主页「最新」档子排序模式（全局档，对齐鸿蒙 latestSortMode）：
     * 0 = 按回复时间排序（sort_type 0）/ 1 = 按发帖时间排序（sort_type 1，缺省零回归）。
     * 仅「最新」档生效；热门 / 精选不读本值。
     */
    fun latestSortMode(): Int = p()?.getInt(KEY_LATEST_SORT_MODE, 1) ?: 1
    fun setLatestSortMode(mode: Int) {
        val v = if (mode == 0) 0 else 1
        p()?.edit()?.putInt(KEY_LATEST_SORT_MODE, v)?.apply()
        diagUiSet("latestSortMode", v)
    }

    /** 帖子沉浸式阅读：鸿蒙默认**关**（缺省 null → false，老用户升级零行为变化） */
    fun immersiveRead(): Boolean = p()?.getBoolean(KEY_IMMERSIVE_READ, false) ?: false
    fun setImmersiveRead(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_IMMERSIVE_READ, v)?.apply()
        diagUiSet("immersiveRead", if (v) 1 else 0)
    }

    fun immersiveReadExtra(): Boolean = p()?.getBoolean(KEY_IMMERSIVE_READ_EXTRA, false) ?: false
    fun setImmersiveReadExtra(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_IMMERSIVE_READ_EXTRA, v)?.apply()
        diagUiSet("immersiveReadExtra", if (v) 1 else 0)
    }

    /**
     * 平板 / 折叠展开「帖子回复单列」开关：默认**关**（老用户零行为变化）。
     * 开启后（仅平板/2in1 与折叠屏展开态生效，阔直屏与手机不受影响）：
     * - 竖屏（含不分栏时的展开态）：帖子详情 / 楼中楼详情的回复区单列；
     * - 横屏分栏：回复区单列，且主楼与回复区 50/50 平分。
     * 状态变更经 ui/theme/Theme.kt 的 ReplyLayoutSwitch.rev 驱动已挂载页面即时重组。
     */
    fun tabletReplySingleColumn(): Boolean = p()?.getBoolean(KEY_TABLET_REPLY_SINGLE, false) ?: false
    fun setTabletReplySingleColumn(v: Boolean) {
        p()?.edit()?.putBoolean(KEY_TABLET_REPLY_SINGLE, v)?.apply()
        diagUiSet("tabletReplySingleColumn", if (v) 1 else 0)
    }

    /** 字号档位 0..5（对应 0.85 / 0.95 / 1.00 / 1.10 / 1.20 / 1.35） */
    fun fontSizeLevel(): Int = p()?.getInt(KEY_FONT_SIZE_LEVEL, 2) ?: 2
    fun setFontSizeLevel(v: Int) {
        val lv = v.coerceIn(0, 5)
        p()?.edit()?.putInt(KEY_FONT_SIZE_LEVEL, lv)?.apply()
        diagUiSet("fontSizeLevel", lv)
    }

    // ---- 进吧（关注吧排序 / 置顶，对齐鸿蒙 `FOLLOW_FORUM_SORT` / `PIN_FOLLOW_FORUM`） ----

    /** 0 名称正序 / 1 名称倒序 / 2 最早关注 / 3 最新关注（默认） */
    fun followForumSort(): Int = p()?.getInt(KEY_FOLLOW_SORT, 3) ?: 3
    fun setFollowForumSort(v: Int) {
        p()?.edit()?.putInt(KEY_FOLLOW_SORT, v)?.apply()
        diagUiSet("followForumSort", v)
    }

    fun pinnedForums(): List<String> =
        p()?.getString(KEY_PINNED_FORUMS, null)
            ?.split('\u0001')
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    fun setPinnedForums(list: List<String>) =
        p()?.edit()?.putString(KEY_PINNED_FORUMS, list.joinToString("\u0001"))?.apply()

    // ---- 一键签到 ----

    // 默认对齐贴吧 Lite：慢速模式 / 官方一键签到均默认开启（老用户显式写过 false 的保持 false）
    fun autoSignSlowMode(): Boolean = p()?.getBoolean(KEY_AUTO_SIGN_SLOW, true) ?: true
    fun setAutoSignSlowMode(v: Boolean) = p()?.edit()?.putBoolean(KEY_AUTO_SIGN_SLOW, v)?.apply()

    fun autoSignUseOfficial(): Boolean = p()?.getBoolean(KEY_AUTO_SIGN_OFFICIAL, true) ?: true
    fun setAutoSignUseOfficial(v: Boolean) = p()?.edit()?.putBoolean(KEY_AUTO_SIGN_OFFICIAL, v)?.apply()

    // ---- 诊断日志（存储 `diag_level`：`"0"` 标准 / `"1"` 详细；getter 仍返回 standard/detail 字符串） ----

    fun diagEnabled(): Boolean = p()?.getBoolean(KEY_DIAG_ENABLED, false) ?: false
    fun setDiagEnabled(v: Boolean) = p()?.edit()?.putBoolean(KEY_DIAG_ENABLED, v)?.apply()

    /** `standard` / `detail` */
    fun diagLevel(): String = if (p()?.getString(KEY_DIAG_LEVEL, "0") == "1") "detail" else "standard"
    fun setDiagLevel(v: String) = p()?.edit()?.putString(KEY_DIAG_LEVEL, if (v == "detail") "1" else "0")?.apply()

    /** 最近一次导出时间戳（`yyyyMMdd_HHmmss`） */
    fun diagLastExport(): String = p()?.getString(KEY_DIAG_LAST_EXPORT, "") ?: ""
    fun setDiagLastExport(v: String) = p()?.edit()?.putString(KEY_DIAG_LAST_EXPORT, v)?.apply()

    /** 上次异常退出待提示时间戳（毫秒字符串，空串 = 无） */
    fun diagCrashPending(): String = p()?.getString(KEY_DIAG_CRASH_PENDING, "") ?: ""
    fun setDiagCrashPending(v: String) = p()?.edit()?.putString(KEY_DIAG_CRASH_PENDING, v)?.apply()

    /** 崩溃时刻同步落盘（`commit` 保证进程退出前写入磁盘） */
    fun setDiagCrashPendingSync(v: String) {
        runCatching { p()?.edit()?.putString(KEY_DIAG_CRASH_PENDING, v)?.commit() }
    }

    /** 诊断 `ui/set` 事件（关闭时零开销：先读内存开关，不拼字符串） */
    private fun diagUiSet(key: String, value: Any) {
        val b = com.tiebapura.app.data.diag.DiagBeacon
        if (b.enabled) b.event("ui", "set", "key=$key&value=$value")
    }

    // ---- M5：引导 / 隐私闸门 ----

    fun onboardingDone(): Boolean = p()?.getBoolean(KEY_ONBOARDING_DONE, false) ?: false
    fun setOnboardingDone(v: Boolean) = p()?.edit()?.putBoolean(KEY_ONBOARDING_DONE, v)?.apply()

    /** 已同意的隐私政策版本（空 = 未同意）；F-001 版本号 `2.0.0` */
    fun privacyAgreed(): String = p()?.getString(KEY_PRIVACY_AGREED, "") ?: ""
    fun setPrivacyAgreed(version: String) = p()?.edit()?.putString(KEY_PRIVACY_AGREED, version)?.apply()

    // ---- M5：个人内容 / 关注列表 / 黑名单排序与缓存（按 uid 隔离） ----

    /** 用户主页帖子排序：0 最新时间（默认）/ 1 最早时间 */
    fun userPostsSort(uid: String): Int = p()?.getInt("${KEY_USER_POSTS_SORT}_$uid", 0) ?: 0
    fun setUserPostsSort(uid: String, mode: Int) =
        p()?.edit()?.putInt("${KEY_USER_POSTS_SORT}_$uid", if (mode == 1) 1 else 0)?.apply()

    /** 关注列表排序：0 名称正序 / 1 名称倒序 / 2 最早关注 / 3 最新关注（默认） */
    fun followListSort(uid: String): Int = p()?.getInt("${KEY_FOLLOW_LIST_SORT}_$uid", 3) ?: 3
    fun setFollowListSort(uid: String, mode: Int) =
        p()?.edit()?.putInt("${KEY_FOLLOW_LIST_SORT}_$uid", mode)?.apply()

    /** 关注列表模式：`mutual` 互相关注 / `all` 我的关注（null = 首次按互关人数兜底） */
    fun followListMode(uid: String): String? = p()?.getString("${KEY_FOLLOW_LIST_MODE}_$uid", null)
    fun setFollowListMode(uid: String, mode: String) =
        p()?.edit()?.putString("${KEY_FOLLOW_LIST_MODE}_$uid", mode)?.apply()

    /** 黑名单排序：0 名称正序 / 1 名称倒序 / 2 最早拉黑 / 3 最新拉黑（默认） */
    fun blacklistSort(uid: String): Int = p()?.getInt("${KEY_BLACKLIST_SORT}_$uid", 3) ?: 3
    fun setBlacklistSort(uid: String, mode: Int) =
        p()?.edit()?.putInt("${KEY_BLACKLIST_SORT}_$uid", mode)?.apply()

    /** 黑名单 perm 本地记忆兜底（JSON `{follow,interact,chat}`；查询接口失败时回显） */
    fun blacklistPerm(uid: String): String? = p()?.getString("${KEY_BLACKLIST_PERM}_$uid", null)
    fun setBlacklistPerm(uid: String, json: String) =
        p()?.edit()?.putString("${KEY_BLACKLIST_PERM}_$uid", json)?.apply()

    fun clearBlacklistPerm(uid: String) =
        p()?.edit()?.remove("${KEY_BLACKLIST_PERM}_$uid")?.apply()

    // ---- 退出登录时清理 ----

    /** 换号/退出需要清会话级设置（保留与账号无关的开关） */
    fun clearAccountScoped() {
        p()?.edit()?.remove(KEY_ONLY_FOLLOW)?.apply()
    }
}
