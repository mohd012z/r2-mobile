package com.msa.r2mobile
import java.security.MessageDigest
object ReverseInspector {
 fun inspect(hex:String):Map<String,Any>{
  require(hex.length in 2..256 && hex.length%2==0 && hex.all{it in "0123456789abcdefABCDEF"})
  val b=hex.chunked(2).map{it.toInt(16)}
  val magic=when { b.take(4)==listOf(127,69,76,70)->"ELF"; b.take(4)==listOf(100,101,120,10)->"DEX"; b.take(4)==listOf(80,75,3,4)->"ZIP";else->"unknown" }
  val strings=mutableListOf<Map<String,Any>>();var p=0
  while(p<b.size){val start=p;while(p<b.size && b[p] in 32..126)p++;if(p-start>=4)strings.add(mapOf("offset" to start,"text" to b.subList(start,p).map{it.toChar()}.joinToString("")));if(p==start)p++}
  return mapOf("formatHint" to magic,"bytes" to b.size,"strings" to strings,"sha256" to MessageDigest.getInstance("SHA-256").digest(b.map{it.toByte()}.toByteArray()).joinToString(""){"%02x".format(it.toInt() and 255)},"scope" to "sample only; magic is not format validation")
 }
}
