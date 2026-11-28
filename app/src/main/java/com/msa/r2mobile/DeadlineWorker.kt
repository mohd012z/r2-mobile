package com.msa.r2mobile
import java.util.concurrent.*
class DeadlineWorker : AutoCloseable {
 private val pool = ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,ArrayBlockingQueue<Runnable>(4))
 private val clock = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
 private val tasks = mutableSetOf<FutureTask<*>>()
 private var closed = false
 @Synchronized fun <T> submit(ms: Long, work: () -> T): Future<T> {
  require(ms in 1..120000)
  check(!closed)
  var alarm: ScheduledFuture<*>? = null
  val task = object: FutureTask<T>(Callable { work() }) {
   override fun done() { synchronized(this@DeadlineWorker) { alarm?.cancel(false); tasks.remove(this); pool.remove(this) } }
  }
  tasks.add(task)
  try { alarm = clock.schedule({ task.cancel(true) },ms,TimeUnit.MILLISECONDS); pool.execute(task) }
  catch(e: RejectedExecutionException) { task.cancel(false); throw e }
  return task
 }
 @Synchronized fun cancelAll() { tasks.toList().forEach { it.cancel(true) }; pool.purge() }
 @Synchronized override fun close() { closed = true; cancelAll(); pool.shutdownNow(); clock.shutdownNow() }
}
