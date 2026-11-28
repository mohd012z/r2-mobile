package com.msa.r2mobile
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class RuntimeCore(private val root: File) {
    private val gate = NativeGate(File(root,"models"))
    val tools = setOf("native.capabilities", "model.inspect", "artifact.inspect", "codec.base64", "vector.compare", "auto.plan", "icon.generate", "toolchain.inspect", "metadata.inspect", "reverse.inspect", "hermes.inspect")
    fun dispatch(tool: String, args: Map<String,String>): Map<String,Any> {
        require(tool in tools)
        return when(tool) {
            "native.capabilities" -> { require(args.isEmpty()); mapOf("tools" to tools.sorted(), "compiler" to "disabled", "inference" to "unavailable") }
            "reverse.inspect" -> { require(args.keys == setOf("hex")); ReverseInspector.inspect(args.getValue("hex")) }
            "hermes.inspect" -> { require(args.keys == setOf("hex")); Metadata79.inspect(args.getValue("hex")) }
            "metadata.inspect" -> { require(args.keys == setOf("hex")); MetadataInspector.inspect(args.getValue("hex")) }
            "model.inspect" -> { require(args.keys == setOf("name","sha256")); mapOf("bytes" to gate.inspectModel(args.getValue("name"),args.getValue("sha256")), "scope" to "header-and-hash-only") }
            "codec.base64" -> { require(args.keys == setOf("mode","input")); Intelligence.codec(args.getValue("mode"),args.getValue("input")) }
            "vector.compare" -> { require(args.keys == setOf("a","b")); mapOf("score" to Intelligence.similarity(args.getValue("a"),args.getValue("b"))) }
            "auto.plan" -> { require(args.keys == setOf("goal")); Intelligence.plan(args.getValue("goal")) }
            "toolchain.inspect" -> { require(args.isEmpty()); val roots = (System.getenv("PATH") ?: "").split(File.pathSeparator).filter { it.startsWith("/") }.distinct().take(128).map { File(it) }; mapOf("inventory" to ToolchainInventory.inspect(roots), "scope" to "PATH presence only") }
            "icon.generate" -> { require(args.keys == setOf("name","color")); Graphics.icon(args.getValue("name"),args.getValue("color")) }
            else -> { require(args.keys == setOf("name")); gate.exclusive { inspectArtifact(args.getValue("name")) } }
        }
    }
    private fun inspectArtifact(name: String): Map<String,Any> {
        require(Regex("[A-Za-z0-9_-]{1,80}\\.o").matches(name))
        check(!Thread.currentThread().isInterrupted)
        val dir=File(root,"artifacts").canonicalFile
        require(dir.parentFile==root.canonicalFile)
        val f=File(dir,name).canonicalFile
        require(f.parentFile==dir && f.isFile && f.length() in 64..8388608)
        val bytes=f.inputStream().use { java.io.ByteArrayOutputStream().let { out -> val buf=ByteArray(65536); while(true){ check(!Thread.currentThread().isInterrupted); val n=it.read(buf); if(n<0)break; require(out.size()+n<=8388608); out.write(buf,0,n) }; out.toByteArray() } }; require(bytes.size in 64..8388608)
        require(bytes.copyOfRange(0,7).contentEquals(byteArrayOf(127,69,76,70,2,1,1)))
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(b.getShort(16).toInt()==1 && b.getInt(20)==1 && b.getShort(52).toInt()==64)
        val machine=b.getShort(18).toInt(); require(machine==183 || machine==62)
        val offset=b.getLong(40); val size=b.getShort(58).toInt() and 65535; val count=b.getShort(60).toInt() and 65535
        require(size==64 && count>0 && offset>=64 && offset<=bytes.size.toLong()-size.toLong()*count)
        val namesIndex=b.getShort(62).toInt() and 65535
        require(namesIndex==0 || namesIndex<count)
        val namesBase=(offset+namesIndex.toLong()*size).toInt()
        val namesOffset=if(namesIndex==0) 0L else b.getLong(namesBase+24)
        val namesSize=if(namesIndex==0) 0L else b.getLong(namesBase+32)
        if(namesIndex!=0) {
            require(b.getInt(namesBase+4)==3 && namesOffset>=0 && namesSize>0 && namesOffset<=bytes.size.toLong() && namesSize<=bytes.size.toLong()-namesOffset)
            require(bytes[namesOffset.toInt()]==0.toByte())
        }
        fun sectionName(index:Long):String {
            if(namesIndex==0) return ""
            require(index<namesSize)
            val start=(namesOffset+index).toInt()
            val limit=(namesOffset+namesSize).toInt()
            var end=start
            while(end<limit && end-start<=256 && bytes[end]!=0.toByte()) end++
            require(end<limit && end-start<=256)
            return String(bytes,start,end-start,Charsets.UTF_8)
        }
        val details=mutableListOf<Map<String,Any>>()
        for(i in 0 until count){
            check(!Thread.currentThread().isInterrupted)
            val base=(offset+i.toLong()*size).toInt()
            val type=b.getInt(base+4)
            val pos=b.getLong(base+24); val len=b.getLong(base+32)
            require(pos>=0 && len>=0)
            if(type!=8) require(pos<=bytes.size.toLong() && len<=bytes.size.toLong()-pos)
            val name=sectionName(b.getInt(base).toLong() and 0xffffffffL)
            if(i<256) details.add(mapOf("name" to name,"index" to i,"type" to (type.toLong() and 0xffffffffL),"offset" to pos,"size" to len,"fileBacked" to (type!=8)))
        }
        return mapOf("architecture" to if(machine==183) "AArch64" else "x86-64", "bytes" to bytes.size,"sections" to count,"sectionDetails" to details,"detailsTruncated" to (count>256),"scope" to "ELF header, table and file-backed section bounds", "sha256" to MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){ "%02x".format(it.toInt() and 255) })
    }
}