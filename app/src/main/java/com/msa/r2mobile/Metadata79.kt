package com.msa.r2mobile
object Metadata79 {
 data class Run(val type:Int,val count:Int,val payload:List<Int>)
 private fun width(t:Int)=when(t){3,4,7->4;5->2;6->1;else->0}
 fun decode(bytes:List<Int>):List<Run>{
  require(bytes.size in 1..128 && bytes.all{it in 0..255});var p=0;var total=0;val runs=mutableListOf<Run>()
  while(p<bytes.size){check(!Thread.currentThread().isInterrupted);val tag=bytes[p++];val t=(tag shr 4) and 7;val n=if(tag and 128!=0){require(p<bytes.size);((tag and 15) shl 8) or bytes[p++]}else tag and 15
   require(n>0 && total+n<=8192);val len=n*width(t);require(len<=bytes.size-p);runs.add(Run(t,n,bytes.subList(p,p+len).toList()));p+=len;total+=n
  };return runs
 }
 fun encode(runs:List<Run>):List<Int>{val out=mutableListOf<Int>();var total=0;for(r in runs){require(r.type in 0..7 && r.count in 1..4095 && r.payload.size==r.count*width(r.type) && r.payload.all{it in 0..255});total+=r.count;require(total<=8192);if(r.count<=15)out.add((r.type shl 4) or r.count)else{out.add(128 or (r.type shl 4) or (r.count shr 8));out.add(r.count and 255)};out.addAll(r.payload);require(out.size<=128)};require(out.isNotEmpty());return out}
 fun inspect(hex:String):Map<String,Any>{require(hex.length in 2..256 && hex.length%2==0 && hex.all{it in "0123456789abcdefABCDEF"});val bytes=hex.chunked(2).map{it.toInt(16)};val runs=decode(bytes);var offset=0;return mapOf("bytes" to bytes.size,"elements" to runs.sumOf{it.count},"runs" to runs.map{val start=offset;val tag=bytes[offset];offset+= (if(tag and 128!=0)2 else 1)+it.payload.size;mapOf("offset" to start,"type" to it.type,"count" to it.count,"payloadBytes" to it.payload.size)},"scope" to "read-only run structure; format semantics unverified")}
}
