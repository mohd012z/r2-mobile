package com.msa.r2mobile
import java.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.spec.GCMParameterSpec
object AssetCrypto {
 private const val limit=1048576
 private val rng=SecureRandom()
 private fun key(password:CharArray,salt:ByteArray):SecretKeySpec {
  require(password.size in 12..256)
  val spec=PBEKeySpec(password,salt,600000,256)
  return try { val raw=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded; try{SecretKeySpec(raw,"AES")}finally{raw.fill(0)} } finally {spec.clearPassword()}
 }
 fun seal(data:ByteArray,password:CharArray):String {
  require(data.size<=limit);val salt=ByteArray(16).also(rng::nextBytes);val iv=ByteArray(12).also(rng::nextBytes)
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(password,salt),GCMParameterSpec(128,iv));c.updateAAD("MSA61:v1".toByteArray());return Base64.getEncoder().encodeToString(byteArrayOf(1)+salt+iv+c.doFinal(data))
 }
 fun open(encoded:String,password:CharArray):ByteArray {
  require(encoded.length<=1398164);val b=Base64.getDecoder().decode(encoded);require(b.size in 45..limit+45 && b[0]==1.toByte() && Base64.getEncoder().encodeToString(b)==encoded)
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(password,b.copyOfRange(1,17)),GCMParameterSpec(128,b.copyOfRange(17,29)));c.updateAAD("MSA61:v1".toByteArray());return c.doFinal(b,29,b.size-29)
 }
 fun toastSource(long:Boolean):String = "Toast.makeText(context, message, Toast.LENGTH_${if(long) "LONG" else "SHORT"}).show()"
 fun svgBase64(name:String,color:String):String=Base64.getEncoder().encodeToString(Graphics.icon(name,color).getValue("svg").toString().toByteArray(Charsets.UTF_8))
}