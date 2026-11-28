package com.msa.r2mobile
/** Typed local adapter, not a JSON-RPC transport. */
class Gateway(private val runtime: RuntimeCore) {
 data class Response(val id:String,val result:Map<String,Any>?=null,val error:String?=null)
 fun call(id:String,tool:String,args:Map<String,String>):Response {
  require(Regex("[A-Za-z0-9_-]{1,80}").matches(id))
  if(tool.length>80 || args.size>4 || args.any{it.key.length>80 || it.value.length>256}) return Response(id,error="INVALID_ARGUMENT")
  return try { Response(id,result=runtime.dispatch(tool,args.toMap())) }
  catch(e:Exception){ if(e is InterruptedException) Thread.currentThread().interrupt(); Response(id,error="OPERATION_REJECTED") }
 }
}