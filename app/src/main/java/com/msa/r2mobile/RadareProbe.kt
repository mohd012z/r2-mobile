package com.msa.r2mobile

import java.io.File
import java.util.concurrent.TimeUnit

/** Offline engine smoke probe. No imported artifact or arbitrary command is executed. */
object RadareProbe {
    fun version(engine: File, work: File): String {
        require(engine.isFile && engine.canExecute()) { "Radare2 executable missing" }
        val output = File.createTempFile("r2-probe-", ".log", work)
        try {
            val process = ProcessBuilder(engine.absolutePath, "-v")
                .directory(work).redirectErrorStream(true).redirectOutput(output).start()
            try {
                check(process.waitFor(3, TimeUnit.SECONDS)) { "Radare2 probe timed out" }
                check(process.exitValue() == 0) { "Radare2 probe failed" }
                check(output.length() in 1..16384) { "Unexpected probe output size" }
                return output.readText(Charsets.UTF_8).take(4096)
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
        } finally { output.delete() }
    }
}
