package com.tiebapura.app.data.net

import java.net.URLEncoder
import java.security.MessageDigest

/**
 * 签名工具。**验收标准 = 与鸿蒙实现逐字节一致**（M1 契约测试）。
 */
object Sign {

    /** 小写十六进制 MD5（UTF-8） */
    fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(Character.forDigit(v shr 4, 16))
            sb.append(Character.forDigit(v and 0x0F, 16))
        }
        return sb.toString()
    }

    /**
     * PC 网页端点签名（aiotieba `_pc_sign`）：
     * 参数按 key **升序**拼 `key=value`（无分隔符），末尾追加密钥，取小写 MD5。
     */
    fun pcSign(params: Map<String, String>, secret: String): String {
        val raw = params.keys.sorted().joinToString(separator = "") { key -> "$key=${params[key]}" }
        return md5Hex(raw + secret)
    }

    /**
     * 百度客户端 API 签名（`signTiebaForm`）：
     * 表单按 key 升序拼 `key=value`（无分隔符）+ `tiebaclient!!!`，取**小写** MD5
     * （大写会被服务端判签名错误，返回「未知错误」）。
     */
    fun clientSign(params: Map<String, String>): String {
        val raw = params.keys.sorted().joinToString(separator = "") { key -> "$key=${params[key]}" }
        return md5Hex("$raw" + "tiebaclient!!!")
    }

    /** `key=value` 查询串（值做 URL 编码，行为与鸿蒙 encodeURIComponent 一致） */
    fun query(params: Map<String, String>): String =
        params.entries.joinToString(separator = "&") { (k, v) ->
            "${encode(k)}=${encode(v)}"
        }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
}
