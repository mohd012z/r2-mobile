package com.msa.r2mobile
import java.io.File
/** Presence only: never executes discovered binaries or accepts shell commands. */
object ToolchainInventory {
 private val names=listOf("java","javac","kotlinc","d8","r8","zipalign","apksigner","aapt2","r2","clang","readelf","gradle","adb","cmake","ninja")
 fun inspect(roots:List<File>):Map<String,String> {
  require(roots.size<=128)
  return names.associateWith { name -> if(roots.any { File(it,name).let { f -> f.isFile && f.canExecute() } }) "PRESENT_UNVERIFIED" else "MISSING" }
 }
}