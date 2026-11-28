package com.msa.r2mobile

/** Fixed read-only command contract. Does not assert that the plugin is installed. */
object GhidraCommands {
    fun discovery(operation: String): String = when (operation) {
        "languages" -> "pdgs"
        "language" -> "pdgss"
        else -> throw IllegalArgumentException("Unsupported discovery operation")
    }

    fun command(operation: String, address: String): String {
        require(Regex("0x[0-9a-fA-F]{1,16}").matches(address)) { "Invalid address" }
        val op = when (operation) {
            "decompile" -> "pdgj"
            "offsets" -> "pdgo"
            "pcode" -> "pdgsd 16"
            "controlflow" -> "pdgtj"
            "xml" -> "pdgx"
            "graph" -> "agfj"
            "disassembly" -> "pdj 32"
            else -> throw IllegalArgumentException("Unsupported operation")
        }
        return "s " + address + ";af;" + op
    }
}
