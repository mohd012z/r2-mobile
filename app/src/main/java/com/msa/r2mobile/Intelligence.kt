package com.msa.r2mobile
import java.util.Base64
import java.security.MessageDigest
import kotlin.math.sqrt
object Intelligence {
 fun codec(mode:String,input:String):Map<String,Any>{
  require(input.length<=256)
  val bytes=when(mode){"encode"->input.toByteArray(Charsets.UTF_8);"decode"->Base64.getDecoder().decode(input).also{require(Base64.getEncoder().encodeToString(it)==input)};else->error("mode")}
  return mapOf("base64" to Base64.getEncoder().encodeToString(bytes),"hex" to bytes.joinToString(""){"%02x".format(it.toInt() and 255)},"bytes" to bytes.size,"sha256" to MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it.toInt() and 255)})
 }
 private fun vector(s:String):Map<String,Int>{require(s.length<=256);return Regex("[a-z0-9_]+").findAll(s.lowercase(java.util.Locale.ROOT)).map{it.value}.groupingBy{it}.eachCount()}
 fun similarity(a:String,b:String):Double{val x=vector(a);val y=vector(b);val dot=x.entries.sumOf{it.value.toDouble()*(y[it.key]?:0)};val norm=sqrt(x.values.sumOf{it.toDouble()*it}*y.values.sumOf{it.toDouble()*it});return if(norm==0.0)0.0 else (dot/norm).coerceIn(0.0,1.0)}
 fun plan(goal:String):Map<String,Any>{require(goal.isNotBlank()&&goal.length<=256);val g=goal.lowercase(java.util.Locale.ROOT);val route=when{ "compile" in g||"repair" in g->"review_required";"model" in g->"model.inspect";"elf" in g||"artifact" in g->"artifact.inspect";else->"native.capabilities"};return mapOf("route" to route,"executed" to false,"requiresApproval" to true)}
}