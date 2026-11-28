import com.msa.r2mobile.GhidraCommands
fun main() {
 check(GhidraCommands.discovery("languages") == "pdgs"); println("PASS languages")
 check(GhidraCommands.discovery("language") == "pdgss"); println("PASS language")
 check(runCatching { GhidraCommands.discovery("pdg;!") }.exceptionOrNull() is IllegalArgumentException); println("PASS invalid discovery")
 for ((op,cmd) in mapOf("decompile" to "pdgj", "offsets" to "pdgo", "pcode" to "pdgsd 16", "controlflow" to "pdgtj", "xml" to "pdgx", "graph" to "agfj", "disassembly" to "pdj 32")) {
 check(GhidraCommands.command(op,"0x1234")=="s 0x1234;af;$cmd"); println("PASS $op")
 }
 for (addr in listOf("0x1;!id", "", "0x12345678901234567", "0xzz", "0x1\n")) {
 check(runCatching { GhidraCommands.command("decompile",addr) }.exceptionOrNull() is IllegalArgumentException); println("PASS invalid address rejection")
 }
 check(runCatching { GhidraCommands.command("unknown","0x1") }.exceptionOrNull() is IllegalArgumentException); println("PASS unknown operation rejection")
}
