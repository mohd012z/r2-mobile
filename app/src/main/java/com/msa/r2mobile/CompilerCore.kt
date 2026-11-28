package com.msa.r2mobile

import java.io.File
import java.util.concurrent.TimeUnit

/** Host-side capability probe only. Never executes uploaded source. */
object CompilerCore {
    data class Tool(val name: String, val args: List<String>)
    val tools = listOf(Tool("node",listOf("--version")),Tool("python3",listOf("--version")),Tool("clang",listOf("--version")),Tool("javac",listOf("-version")),Tool("kotlinc",listOf("-version")))
    fun probe(name: String, roots: List<File>): String {
        val tool = tools.singleOrNull { it.name == name } ?: return "UNSUPPORTED"
        val binary = roots.asSequence().map { File(it,tool.name) }.firstOrNull { it.isFile && it.canExecute() } ?: return "MISSING"
        val output = File.createTempFile("msa-probe-", ".log")
        try {
            val p = ProcessBuilder(listOf(binary.absolutePath)+tool.args).redirectErrorStream(true).redirectOutput(output).start()
            try {
                if (!p.waitFor(5,TimeUnit.SECONDS)) return "TIMEOUT"
                return "EXIT=${p.exitValue()} " + output.inputStream().use { ByteArray(4096).let { b -> String(b,0,it.read(b).coerceAtLeast(0),Charsets.UTF_8) } }
            } finally { if(p.isAlive) p.destroyForcibly() }
        } finally { output.delete() }
    }
}