/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A colour resource and the value it should have. */
internal data class NamedColor(val id: Int, val name: String, val value: Int)

/**
 * Compiles [colors] into a resource table, the binary format that the resources of an app are shipped in. The system
 * lets it take the place of the colours that came with the app.
 *
 * Every colour is written twice, for day and for night. A value for the night would otherwise win over one for any time.
 *
 * All chunks start with their type, the size of their header and their full size. Their layout is defined by
 * `ResourceTypes.h` in Android's sources.
 */
internal fun colorTable(packageName: String, colors: List<NamedColor>): ByteArray {
    val typeId = colors.first().id shr 16 and 0xff
    val types = strings(List(typeId) { if (it == typeId - 1) "color" else "?$it" })
    val keys = strings(colors.map { it.name })
    val header =
        bytes(PACKAGE_HEADER - CHUNK_HEADER) {
            putInt(colors.first().id ushr 24)
            packageName.take(PACKAGE_NAME - 1).forEach(::putChar)
            position(4 + PACKAGE_NAME * 2)
            putInt(PACKAGE_HEADER)
            putInt(typeId)
            putInt(PACKAGE_HEADER + types.size)
            putInt(colors.size)
        }
    val content = chunk(TYPE_PACKAGE, header, types, keys, spec(typeId, colors), values(typeId, colors, 0), values(typeId, colors, NIGHT))
    return chunk(TYPE_TABLE, bytes(4) { putInt(1) }, strings(emptyList()), content)
}

/** Which of the colours there are, and that they depend on the time of day. */
private fun spec(typeId: Int, colors: List<NamedColor>): ByteArray {
    val flags = colors.associate { it.entry to (IS_PUBLIC or VARIES_BY_UI_MODE) }
    val header = bytes(8) { putInt(typeId).putInt(colors.entryCount) }
    return chunk(TYPE_SPEC, header, bytes(colors.entryCount * 4) { repeat(colors.entryCount) { putInt(flags[it] ?: 0) } })
}

private fun values(typeId: Int, colors: List<NamedColor>, uiMode: Byte): ByteArray {
    val positions = colors.withIndex().associate { (index, color) -> color.entry to index * ENTRY }
    val header =
        bytes(12 + CONFIG) {
            putInt(typeId).putInt(colors.entryCount)
            putInt(CHUNK_HEADER + capacity() + colors.entryCount * 4)
            val config = position()
            putInt(CONFIG)
            put(config + CONFIG_UI_MODE, uiMode)
        }
    val offsets = bytes(colors.entryCount * 4) { repeat(colors.entryCount) { putInt(positions[it] ?: NO_ENTRY) } }
    val entries =
        bytes(colors.size * ENTRY) {
            colors.forEachIndexed { index, color ->
                putShort(8).putShort(ENTRY_IS_PUBLIC).putInt(index)
                putShort(8).put(0).put(VALUE_IS_ARGB).putInt(color.value)
            }
        }
    return chunk(TYPE_VALUES, header, offsets, entries)
}

/** A pool of short strings. */
private fun strings(strings: List<String>): ByteArray {
    val text = ByteArrayOutputStream()
    val offsets = strings.map { string ->
        val start = text.size()
        val encoded = string.toByteArray()
        require(encoded.size == string.length && encoded.size < 0x80) { "Not a short name: $string" }
        text.write(string.length)
        text.write(encoded.size)
        text.write(encoded)
        text.write(0)
        start
    }
    while (text.size() % 4 != 0) text.write(0)
    val header =
        bytes(20) {
            putInt(strings.size).putInt(0).putInt(STRINGS_ARE_UTF8)
            putInt(if (strings.isEmpty()) 0 else CHUNK_HEADER + capacity() + strings.size * 4)
        }
    return chunk(TYPE_STRINGS, header, bytes(strings.size * 4) { offsets.forEach(::putInt) }, text.toByteArray())
}

private fun chunk(type: Short, header: ByteArray, vararg content: ByteArray): ByteArray {
    val headerSize = CHUNK_HEADER + header.size
    return bytes(headerSize + content.sumOf { it.size }) {
        putShort(type).putShort(headerSize.toShort()).putInt(capacity())
        put(header)
        content.forEach(::put)
    }
}

private inline fun bytes(size: Int, write: ByteBuffer.() -> Unit): ByteArray =
    ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(write).array()

private val NamedColor.entry: Int
    get() = id and 0xffff

private val List<NamedColor>.entryCount: Int
    get() = maxOf { it.entry } + 1

private const val TYPE_STRINGS: Short = 0x0001
private const val TYPE_TABLE: Short = 0x0002
private const val TYPE_PACKAGE: Short = 0x0200
private const val TYPE_VALUES: Short = 0x0201
private const val TYPE_SPEC: Short = 0x0202

private const val CHUNK_HEADER = 8
private const val PACKAGE_HEADER = 288
private const val PACKAGE_NAME = 128
private const val STRINGS_ARE_UTF8 = 0x100
private const val IS_PUBLIC = 0x40000000
private const val VARIES_BY_UI_MODE = 0x0200

/** Size of the description of what the values are for, and where in it the time of day is. */
private const val CONFIG = 64
private const val CONFIG_UI_MODE = 29
private const val NIGHT: Byte = 0x20

private const val ENTRY = 16
private const val ENTRY_IS_PUBLIC: Short = 2
private const val VALUE_IS_ARGB: Byte = 0x1c
private const val NO_ENTRY = -1
