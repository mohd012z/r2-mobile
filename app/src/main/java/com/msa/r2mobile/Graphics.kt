package com.msa.r2mobile
import java.util.Base64
import java.security.MessageDigest
object Graphics {
 private val paths=mapOf("check" to "M5,12 L10,17 L19,7", "close" to "M6,6 L18,18 M18,6 L6,18", "code" to "M8,6 L2,12 L8,18 M16,6 L22,12 L16,18", "search" to "M10,3 A7,7 0 1,0 10,17 A7,7 0 1,0 10,3 M15,15 L21,21")
 fun icon(name:String,color:String):Map<String,Any>{
  require(Regex("#[0-9A-Fa-f]{6}").matches(color)); val p=paths[name]?:error("Unknown icon")
  return mapOf("svg" to "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 24 24\"><path d=\"$p\" fill=\"none\" stroke=\"$color\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/></svg>","android" to "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\" android:width=\"24dp\" android:height=\"24dp\" android:viewportWidth=\"24\" android:viewportHeight=\"24\"><path android:pathData=\"$p\" android:fillColor=\"#00000000\" android:strokeColor=\"$color\" android:strokeWidth=\"2\" android:strokeLineCap=\"round\" android:strokeLineJoin=\"round\"/></vector>")
 }
 fun image(input:String):Map<String,Any>{
  require(input.length in 4..1398104); val b=Base64.getDecoder().decode(input); require(b.size<=1048576 && Base64.getEncoder().encodeToString(b)==input)
  val png=byteArrayOf(-119,80,78,71,13,10,26,10)
  val mime=when {b.size>=24 && b.copyOfRange(0,8).contentEquals(png) && b.copyOfRange(12,16).contentEquals("IHDR".toByteArray())->"image/png"; b.size>=4 && b[0]==(-1).toByte() && b[1]==(-40).toByte() && b[2]==(-1).toByte() && b[b.lastIndex-1]==(-1).toByte() && b.last()==(-39).toByte()->"image/jpeg";else->error("Unsupported image signature")}
  return mapOf("mime" to mime,"bytes" to b.size,"sha256" to MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it.toInt() and 255)},"scope" to "signature only; not decoded")
 }
}