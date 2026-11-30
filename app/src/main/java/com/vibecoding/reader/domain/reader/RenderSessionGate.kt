package com.vibecoding.reader.domain.reader

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 阅读渲染会话的关闭闸门。
 *
 * PDF 上下滚动会并发渲染多页；若在退出或打开下一本时直接关掉 renderer，
 * 而未等待进行中的渲染，就可能在下一本书打开时崩溃。关闭必须先拒绝新任务，
 * 再等进行中的任务结束，之后旧会话不能再被复用。
 */
class RenderSessionGate {
    private val closed = AtomicBoolean(false)
    private val mutex = Mutex()

    val isClosed: Boolean get() = closed.get()

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runBlocking {
            mutex.withLock { }
        }
    }

    /**
     * 在会话仍打开时执行 [block]；若已关闭或关闭过程中则返回 null，不执行。
     */
    suspend fun <T> withOpen(block: suspend () -> T): T? {
        if (closed.get()) return null
        return mutex.withLock {
            if (closed.get()) null else block()
        }
    }

    companion object {
        /** 路径变化时必须新开会话，绝不能把上一本的 renderer 带到下一本。 */
        fun mustOpenFreshSession(previousPath: String?, nextPath: String): Boolean =
            previousPath == null || previousPath != nextPath
    }
}
