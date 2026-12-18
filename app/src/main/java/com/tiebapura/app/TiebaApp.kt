package com.tiebapura.app

import android.app.Application
import android.app.Application.ActivityLifecycleCallbacks
import android.content.Context
import android.os.Process
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.WriteGuard
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.diag.DiagBeacon
import com.tiebapura.app.data.image.EmojiLoader
import com.tiebapura.app.data.image.ImageCache
import com.tiebapura.app.data.repository.FavoriteCache
import com.tiebapura.app.data.repository.FavoriteStore
import com.tiebapura.app.data.repository.FollowForumCache
import com.tiebapura.app.data.repository.ForumSignStore
import com.tiebapura.app.data.repository.HistoryStore
import com.tiebapura.app.data.repository.HomeCache
import com.tiebapura.app.data.repository.LocalMemeStore
import com.tiebapura.app.data.repository.ProfileRepository
import com.tiebapura.app.data.repository.ReplyLocalStore
import com.tiebapura.app.data.repository.ThreadDetailRepository
import com.tiebapura.app.data.sync.FavSyncManager
import java.io.File

/**
 * 应用入口：所有全局单例 / 存储的初始化统一收口在这里（M5 B0）。
 *
 * 纪律：页面里不许再写 `XxxStore.init(context)` —— 进程启动即就绪，
 * 任何页面（含冷启动直达页）直接读 SettingsStore / 缓存都不会拿到默认空值。
 */
class TiebaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val ctx = applicationContext
        SettingsStore.init(ctx)
        DiagBeacon.init(ctx)
        installCrashGuard(ctx)
        AuthManager.init(ctx)
        ImageCache.init(ctx)
        EmojiLoader.init(ctx)
        ForumSignStore.init(ctx)
        ProfileRepository.init(ctx)
        FavoriteStore.init(ctx)
        FavoriteCache.init(ctx)
        ThreadDetailRepository.init(ctx)
        LocalMemeStore.init(ctx)
        ReplyLocalStore.init(ctx)
        WriteGuard.init(ctx)
        HomeCache.init(ctx)
        FollowForumCache.init(ctx)
        HistoryStore.init(ctx)
        com.tiebapura.app.data.repository.PersonalCache.init(ctx)
        com.tiebapura.app.data.repository.UserProfileRepository.init(ctx)
        FavSyncManager.init(ctx)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: android.app.Activity) {
                started++
            }

            override fun onActivityStopped(activity: android.app.Activity) {
                started--
                if (started <= 0) {
                    // 退后台收口：有待执行的防抖变更 → 立即同步一次（受门禁/冷却约束）
                    FavSyncManager.onBackground()
                }
            }

            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
    }

    /**
     * §CRASHGUARD：未捕获异常兜底（对齐鸿蒙 `EntryAbility.setupCrashGuard`）：
     * - 诊断错误写入缓冲（关闭时首行短路）；
     * - 同步落盘 `filesDir/crash_logs/crash_<ts>.log`（保留最近 3 份），附诊断尾快照（200 条）；
     * - 同步写入 `diag_crash_pending_ts` 标记，下次进设置 → 更多 提示用户导出日志。
     * 纯诊断/护栏，不改任何业务行为。
     */
    private fun installCrashGuard(ctx: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { recordCrash(ctx, t, e) }
            if (prev != null) {
                prev.uncaughtException(t, e)
            } else {
                Process.killProcess(Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    private fun recordCrash(ctx: Context, t: Thread, e: Throwable) {
        val ts = System.currentTimeMillis()
        val msg = sanitizeUrls(e.message ?: e.toString())
        val stack = sanitizeUrls(e.stackTraceToString())
        DiagBeacon.error(msg, stack)
        SettingsStore.setDiagCrashPendingSync(ts.toString())
        val dir = File(ctx.filesDir, "crash_logs")
        if (!dir.exists()) dir.mkdirs()
        val sb = StringBuilder()
        sb.append("ts=").append(ts).append('\n')
        sb.append("name=").append(e.javaClass.name).append('\n')
        sb.append("message=").append(msg).append('\n')
        sb.append("thread=").append(t.name).append('\n')
        sb.append("stack=").append(stack).append('\n')
        val snap = DiagBeacon.crashSnapshot()
        if (snap.isNotEmpty()) {
            sb.append("\n--- diag tail (").append(DiagBeacon.size())
                .append(" events, dropped=").append(DiagBeacon.dropped()).append(") ---\n")
            sb.append(snap)
        }
        File(dir, "crash_$ts.log").writeText(sb.toString())
        val names = dir.listFiles { f -> f.isFile && f.name.startsWith("crash_") }
            ?.sortedBy { it.name } ?: return
        var excess = names.size - 3
        for (f in names) {
            if (excess <= 0) break
            runCatching { f.delete() }
            excess--
        }
    }

    private fun sanitizeUrls(s: String): String = URL_QUERY_REGEX.replace(s, "$1")

    companion object {
        private val URL_QUERY_REGEX = Regex("(https?://[^\\s)\\]\"']+)\\?[^\\s)\\]\"']*")
    }
}
