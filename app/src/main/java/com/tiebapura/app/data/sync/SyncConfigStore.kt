package com.tiebapura.app.data.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * 同步配置存储（对齐鸿蒙 `CACHE_KEY.SYNC_*` 键名，方案 docs/收藏分类坚果云同步方案.md §4.4）。
 *
 * - 独立库 `tp_sync`：**密码加密落盘**（`EncryptedSharedPreferences`，与 AuthManager 同套），
 *   加密不可用时退回明文库 `tp_sync_plain`（功能不中断，隐私降级登记）；
 * - 键名与鸿蒙一致：`favorite_sync_*`；ETag / 载荷缓存键按同一库存放；
 * - 上次同步状态 JSON `{ok,at,msg}`（msg 为机器码或错误文案，供设置页映射文案）。
 */
object SyncConfigStore {

    private const val FILE = "tp_sync"
    private const val FILE_FALLBACK = "tp_sync_plain"

    const val KEY_ENABLED = "favorite_sync_enabled"
    const val KEY_WIFI_ONLY = "favorite_sync_wifi_only"
    const val KEY_SERVER = "favorite_sync_server"
    const val KEY_ACCOUNT = "favorite_sync_account"
    const val KEY_APP_PASSWORD = "favorite_sync_app_password"
    const val KEY_DIR = "favorite_sync_dir"
    const val KEY_LAST_STATE = "favorite_sync_last_state"
    const val KEY_DEVICE_ID = "favorite_sync_device_id"
    const val KEY_ETAG_FAV = "favorite_sync_etag_fav"
    const val KEY_CACHE_FAV = "favorite_sync_cache_fav"
    const val KEY_ETAG_MEME = "favorite_sync_etag_meme"
    const val KEY_CACHE_MEME = "favorite_sync_cache_meme"

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        // 测试钩子（仅 debug 构建）：files/tp_sync_override.json 一次性注入配置
        // （{server, account, password, dir}），读后即删——避开 adb 对中文输入法无法稳定
        // 注入 @/数字 的真机测试困境。release 构建不存在该钩子。
        if (com.tiebapura.app.BuildConfig.DEBUG) {
            runCatching {
                val f = java.io.File(context.filesDir, "tp_sync_override.json")
                if (f.exists()) {
                    val o = org.json.JSONObject(f.readText())
                    putString(KEY_SERVER, o.optString("server"))
                    putString(KEY_ACCOUNT, o.optString("account"))
                    putString(KEY_APP_PASSWORD, o.optString("password"))
                    putString(KEY_DIR, o.optString("dir"))
                    f.delete()
                }
            }
        }
    }

    /** 懒建（加密库创建有耗时，不挂在 Application 启动主链上） */
    private fun p(): SharedPreferences {
        prefs?.let { return it }
        val ctx = appContext ?: throw IllegalStateException("SyncConfigStore 未初始化")
        val created = try {
            val masterKey = MasterKey.Builder(ctx)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                ctx,
                FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (_: Throwable) {
            ctx.getSharedPreferences(FILE_FALLBACK, Context.MODE_PRIVATE)
        }
        prefs = created
        return created
    }

    fun putString(key: String, value: String) {
        runCatching { p().edit().putString(key, value).apply() }
    }

    fun getString(key: String, def: String = ""): String =
        runCatching { p().getString(key, null) }.getOrNull() ?: def

    fun putBoolean(key: String, value: Boolean) {
        runCatching { p().edit().putBoolean(key, value).apply() }
    }

    fun getBoolean(key: String, def: Boolean): Boolean =
        runCatching { p().getBoolean(key, def) }.getOrDefault(def)
}
