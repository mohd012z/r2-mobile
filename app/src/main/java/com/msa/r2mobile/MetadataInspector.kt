package com.msa.r2mobile

/** Read-only inspection of Hermes run tags; no file writes or execution. */
object MetadataInspector {
    fun inspect(hex: String): Map<String, Any> {
        require(hex.length in 2..256 && hex.length % 2 == 0 && hex.all { it in "0123456789abcdefABCDEF" })
        val bytes = hex.chunked(2).map { it.toInt(16) }
        var pos = 0
        var elements = 0
        val runs = mutableListOf<Map<String, Int>>()
        while (pos < bytes.size) {
            check(!Thread.currentThread().isInterrupted)
            val start = pos
            val tag = bytes[pos++]
            val type = (tag shr 4) and 7
            val count = if (tag and 128 != 0) {
                require(pos < bytes.size)
                ((tag and 15) shl 8) or bytes[pos++]
            } else tag and 15
            require(count > 0 && elements + count <= 8192)
            val width = when(type) { 3,4,7 -> 4; 5 -> 2; 6 -> 1; else -> 0 }
            require(count * width <= bytes.size - pos)
            pos += count * width
            elements += count
            runs.add(mapOf("offset" to start, "type" to type, "count" to count, "payloadBytes" to count * width))
        }
        return mapOf("bytes" to bytes.size, "elements" to elements, "runs" to runs, "scope" to "read-only run structure; format semantics unverified")
    }
}
