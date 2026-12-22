package red.man10.man10altcheck

import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CompletableFuture
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal class DefaultAltCheckApi(private val repository: JdbcAltCheckRepository) : AltCheckApi, AutoCloseable {
    private val executor = ThreadPoolExecutor(
        2, 2, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(100),
        { task -> Thread(task, "Man10AltCheck-DB").apply { isDaemon = true } }
    )
    private val pending = mutableSetOf<CompletableFuture<*>>()
    @Volatile private var closed = false

    override fun getSubAccount(uuid: UUID): List<UUID> {
        check(!closed) { "Man10AltCheck is disabled" }
        return repository.getSubAccount(uuid)
    }

    override fun getSubAccountAsync(uuid: UUID): CompletableFuture<List<UUID>> = submit {
        repository.getSubAccount(uuid)
    }

    internal fun lookupAsync(target: String): CompletableFuture<List<UUID>> = submit {
        val uuid = try {
            UUID.fromString(target)
        } catch (_: IllegalArgumentException) {
            repository.findUuid(target)
        }
        if (uuid == null) emptyList() else getSubAccount(uuid)
    }

    @Synchronized
    private fun <T> submit(operation: () -> T): CompletableFuture<T> {
        if (closed) return CompletableFuture.failedFuture(IllegalStateException("Man10AltCheck is disabled"))
        val future = CompletableFuture<T>()
        pending.add(future)
        future.whenComplete { _, _ -> synchronized(this) { pending.remove(future) } }
        try {
            executor.execute {
                if (!future.isDone) {
                    try {
                        future.complete(operation())
                    } catch (error: Exception) {
                        future.completeExceptionally(error)
                    }
                }
            }
        } catch (error: RejectedExecutionException) {
            future.completeExceptionally(error)
        }
        return future
    }

    override fun close() {
        val unfinished = synchronized(this) {
            if (closed) return
            closed = true
            executor.shutdownNow()
            pending.toList()
        }
        // Complete outside the monitor: callbacks may invoke other plugin code.
        unfinished.forEach { it.completeExceptionally(IllegalStateException("Man10AltCheck is disabled")) }
    }
}
