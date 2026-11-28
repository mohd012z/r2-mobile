package com.msa.r2mobile
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** No shell, no arbitrary executable or source execution. */
class NativeGate(private val modelRoot: File) {
    private val busy = AtomicBoolean(false)
    val tools = setOf("native.capabilities", "model.inspect")
    fun <T> exclusive(block: () -> T): T {
        check(busy.compareAndSet(false,true)) { "Busy" }
        try { return block() } finally { busy.set(false) }
    }
    fun inspectModel(name: String, expected: String): Long = exclusive {
        check(!Thread.currentThread().isInterrupted)
        require(Regex("[A-Za-z0-9_-]{1,80}\\.gguf").matches(name))
        require(Regex("[a-f0-9]{64}").matches(expected))
        val f = File(modelRoot,name)
        require(f.canonicalFile.parentFile == modelRoot.canonicalFile && f.isFile)
        require(f.length() in 24..(4L*1024*1024*1024))
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        f.inputStream().use { input ->
            val header = ByteArray(24)
            java.io.DataInputStream(input).readFully(header)
            require(header.copyOfRange(0,4).contentEquals(byteArrayOf(71,71,85,70)))
            val h=java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            require(h.getInt(4) in 2..3 && h.getLong(8) in 1..1000000 && h.getLong(16) in 0..1000000)
            md.update(header); total=24
            val b=ByteArray(65536)
            while(true){ check(!Thread.currentThread().isInterrupted); val n=input.read(b); if(n<0)break; total+=n; require(total<=4L*1024*1024*1024); md.update(b,0,n) }
        }
        require(md.digest().joinToString(""){ "%02x".format(it.toInt() and 255) }==expected)
        total
    }
}