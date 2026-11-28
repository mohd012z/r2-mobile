package com.msa.r2mobile
/** Bounded in-memory retrieval; no persistent storage or semantic embeddings. */
object Retrieval {
 data class Record(val id:String,val text:String)
 data class Hit(val id:String,val score:Double)
 fun search(query:String, records:List<Record>, limit:Int=10):List<Hit> {
  require(query.isNotBlank() && query.length<=256 && records.size<=2000 && limit in 1..50)
  require(records.map{it.id}.toSet().size==records.size)
  return records.map { r ->
   check(!Thread.currentThread().isInterrupted)
   require(Regex("[A-Za-z0-9_-]{1,80}").matches(r.id))
   Hit(r.id,Intelligence.similarity(query,r.text))
  }.filter{it.score>0}.sortedWith(compareByDescending<Hit>{it.score}.thenBy{it.id}).take(limit)
 }
}