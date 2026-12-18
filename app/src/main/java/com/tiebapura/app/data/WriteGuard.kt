package com.tiebapura.app.data

import android.content.Context
import android.content.SharedPreferences
import com.tiebapura.app.data.model.PublishResult
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

/**
 * 写操作闸门（对齐鸿蒙 `WriteGuard.ets`，F-014）。
 *
 * 只拦「高频 / 重复内容 / 风控后继续重试」三类高危行为；正常单条回复无感。
 * 接入约定：发布前 `acquire(kind, tid, pid, content)`（不通过抛错，文案直接进 toast）；
 * 结果后 `settle(kind, ok, detail)`（风控类失败才进冷却）。
 * 只接回复类（reply / comment / image）；发帖（ComposeThread）按上游只做二次确认。
 */
object WriteGuard {

    enum class Kind(val value: String) {
        REPLY("reply"), COMMENT("comment"), IMAGE("image")
    }

    private const val PREF = "tp_write_guard"
    private const val DAILY_CAP = 50
    private const val DUP_WINDOW_MS = 10 * 60 * 1000L
    private val COOLDOWN_MINUTES = intArrayOf(5, 15, 60)
    private const val IMAGE_MIN_INTERVAL_MS = 15_000L
    private val RISK_PATTERN = Regex("验证码|风控|拦截|频繁|禁言|敏感|审核|不适当|广告")
    private val AUTH_PATTERN = Regex("登录凭证|tbs", RegexOption.IGNORE_CASE)

    private var prefs: SharedPreferences? = null

    private var day: String = ""
    private var count: Int = 0
    private var lastAt: Long = 0
    private var cooldownUntil: Long = 0
    private var failStreak: Int = 0
    private var lastKey: String = ""
    private var lastKeyAt: Long = 0
    private var loaded: Boolean = false

    @Volatile
    private var pendingKey: String = ""
    @Volatile
    private var pendingAt: Long = 0

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        }
        ensureLoaded()
    }

    @Synchronized
    private fun ensureLoaded() {
        if (loaded) return
        val p = prefs
        if (p != null) {
            runCatching {
                val raw = p.getString("state", null)
                if (raw != null) {
                    val o = JSONObject(raw)
                    day = o.optString("day", "")
                    count = o.optInt("count", 0)
                    lastAt = o.optLong("lastAt", 0)
                    cooldownUntil = o.optLong("cooldownUntil", 0)
                    failStreak = o.optInt("failStreak", 0)
                    lastKey = o.optString("lastKey", "")
                    lastKeyAt = o.optLong("lastKeyAt", 0)
                }
            }
        }
        loaded = true
    }

    private fun save() {
        val p = prefs ?: return
        runCatching {
            p.edit().putString(
                "state",
                JSONObject()
                    .put("day", day)
                    .put("count", count)
                    .put("lastAt", lastAt)
                    .put("cooldownUntil", cooldownUntil)
                    .put("failStreak", failStreak)
                    .put("lastKey", lastKey)
                    .put("lastKeyAt", lastKeyAt)
                    .toString(),
            ).apply()
        }
    }

    private fun today(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
        sdf.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        return sdf.format(Date())
    }

    /** 当前最小发送间隔（ms；0 = 关闭间隔） */
    fun intervalMs(): Long {
        return when (SettingsStore.replyIntervalSeconds()) {
            0 -> 0L
            15 -> 15_000L
            else -> 8_000L
        }
    }

    /**
     * 发布前过闸。不通过抛 `IllegalStateException`（message 即 toast 文案）。
     * @param kind reply / comment / image
     */
    @Synchronized
    fun acquire(kind: Kind, tid: String, pid: String, content: String) {
        ensureLoaded()
        val now = System.currentTimeMillis()
        val todayStr = today()
        if (day != todayStr) {
            day = todayStr
            count = 0
        }
        if (cooldownUntil > now) {
            val mins = max(1L, (cooldownUntil - now + 59_999L) / 60_000L)
            throw IllegalStateException("操作过于频繁，请 ${mins} 分钟后再试")
        }
        if (count >= DAILY_CAP) {
            throw IllegalStateException("今日回复已达上限，请明天再试")
        }
        val baseInterval = intervalMs()
        val minInterval = if (kind == Kind.IMAGE) max(baseInterval, IMAGE_MIN_INTERVAL_MS) else baseInterval
        if (minInterval > 0 && lastAt > 0 && now - lastAt < minInterval) {
            val waitSec = max(1L, (minInterval - (now - lastAt) + 999L) / 1000L)
            throw IllegalStateException("操作太频繁，请 $waitSec 秒后再试")
        }
        val key = "$tid|$pid|${content.length}|${content.take(30)}"
        if (lastKey == key && now - lastKeyAt < DUP_WINDOW_MS) {
            throw IllegalStateException("相同内容已发送过，请勿重复发送")
        }
        pendingKey = key
        pendingAt = now
    }

    /**
     * 发布后记账。成功：计入配额、清冷却；风控类失败：连击冷却（5/15/60 分钟）；
     * 普通失败/登录凭证失效不惩罚用户。
     */
    @Synchronized
    fun settle(kind: Kind, ok: Boolean, detail: String) {
        ensureLoaded()
        val now = System.currentTimeMillis()
        if (ok) {
            day = today()
            count += 1
            lastAt = now
            failStreak = 0
            cooldownUntil = 0
            lastKey = pendingKey
            lastKeyAt = pendingAt.takeIf { it > 0 } ?: now
            pendingKey = ""
            pendingAt = 0
            save()
            return
        }
        if (AUTH_PATTERN.containsMatchIn(detail)) {
            // 登录凭证失效不是风控，不惩罚
            return
        }
        if (RISK_PATTERN.containsMatchIn(detail)) {
            failStreak = (failStreak + 1).coerceAtMost(COOLDOWN_MINUTES.size)
            val minutes = COOLDOWN_MINUTES[(failStreak - 1).coerceIn(0, COOLDOWN_MINUTES.size - 1)]
            cooldownUntil = now + minutes * 60_000L
            save()
        }
        pendingKey = ""
        pendingAt = 0
    }

    /** 便捷包装：执行发布块并自动记账 */
    suspend fun runGuarded(kind: Kind, tid: String, pid: String, content: String, block: suspend () -> PublishResult): PublishResult {
        acquire(kind, tid, pid, content)
        return try {
            val result = block()
            settle(kind, true, "")
            result
        } catch (e: Exception) {
            settle(kind, false, e.message.orEmpty())
            throw e
        }
    }
}
