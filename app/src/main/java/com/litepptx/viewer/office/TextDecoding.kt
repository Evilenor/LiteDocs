// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer.office

import java.nio.charset.Charset

/**
 * Decodes plain text/HTML using BOMs and the charset declared by HTML meta tags.
 * Falls back to UTF-8 when the declaration is absent or unsupported.
 */
object TextDecoding {
    private val META_CHARSET = Regex(
        "(?i)<meta[^>]+charset\\s*=\\s*[\"']?\\s*([a-z0-9._:-]+)"
    )
    private val ANY_CHARSET = Regex("(?i)charset\\s*=\\s*([a-z0-9._:-]+)")

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
        val match = META_CHARSET.find(head) ?: ANY_CHARSET.find(head)
        val charset: Charset? = try {
            match?.groupValues?.getOrNull(1)?.let { Charset.forName(it) }
        } catch (_: Throwable) {
            null
        }
        return String(bytes, charset ?: Charsets.UTF_8)
    }
}
