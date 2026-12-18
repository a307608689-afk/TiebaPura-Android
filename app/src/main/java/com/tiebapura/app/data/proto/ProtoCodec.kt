package com.tiebapura.app.data.proto

import java.io.ByteArrayOutputStream

/**
 * Protobuf 编解码（对应鸿蒙 `ProtobufCodec.ets`，逐语义移植）。
 *
 * 只实现本项目用到的子集：varint / length-delimited / fixed32 / fixed64 / double。
 * **验收标准**：与鸿蒙端同参数产出的字节完全一致（M1 契约测试）。
 */
class ProtoWriter {

    private val out = ByteArrayOutputStream(256)

    fun writeVarint(field: Int, value: Long) {
        writeKey(field, 0)
        writeRawVarint(value)
    }

    fun writeVarint(field: Int, value: Int) = writeVarint(field, value.toLong())

    fun writeBool(field: Int, value: Boolean) = writeVarint(field, if (value) 1L else 0L)

    fun writeString(field: Int, value: String) {
        writeKey(field, 2)
        // 空串只写长度 0 的合法字段（鸿蒙 P3.3 根修：编码空串得到 undefined 会抛异常）
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeRawVarint(bytes.size.toLong())
        out.write(bytes)
    }

    fun writeMessage(field: Int, bytes: ByteArray) {
        writeKey(field, 2)
        writeRawVarint(bytes.size.toLong())
        out.write(bytes)
    }

    fun writeDouble(field: Int, value: Double) {
        writeKey(field, 1)
        val bits = java.lang.Double.doubleToRawLongBits(value)
        for (i in 0 until 8) {
            out.write(((bits ushr (i * 8)) and 0xFF).toInt())
        }
    }

    fun toByteArray(): ByteArray = out.toByteArray()

    private fun writeKey(field: Int, wireType: Int) = writeRawVarint(((field shl 3) or wireType).toLong())

    private fun writeRawVarint(value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7F).toInt())
    }
}

class ProtoReader(private val data: ByteArray) {

    var pos: Int = 0
        private set

    val length: Int get() = data.size

    fun hasNext(): Boolean = pos < data.size

    data class Tag(val field: Int, val wire: Int)

    fun readTag(): Tag? {
        if (!hasNext()) return null
        val key = readVarint()
        return Tag(field = (key ushr 3).toInt(), wire = (key and 7L).toInt())
    }

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (pos < data.size && shift < 64) {
            val byte = data[pos++].toInt()
            result = result or ((byte and 0x7F).toLong() shl shift)
            if (byte and 0x80 == 0) return result
            shift += 7
        }
        return result
    }

    fun readInt(): Int = readVarint().toInt()

    fun readBool(): Boolean = readVarint() != 0L

    fun readBytes(): ByteArray {
        val len = readVarint().toInt()
        val safe = len.coerceIn(0, data.size - pos)
        val result = data.copyOfRange(pos, pos + safe)
        pos += safe
        return result
    }

    fun readString(): String = String(readBytes(), Charsets.UTF_8)

    fun skip(wire: Int) {
        when (wire) {
            0 -> readVarint()
            1 -> pos = minOf(data.size, pos + 8)
            2 -> {
                val len = readVarint().toInt()
                pos = minOf(data.size, pos + maxOf(0, len))
            }
            5 -> pos = minOf(data.size, pos + 4)
            else -> pos = data.size
        }
    }
}
