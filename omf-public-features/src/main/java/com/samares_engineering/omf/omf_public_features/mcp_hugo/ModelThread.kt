package com.samares_engineering.omf.omf_public_features.mcp_hugo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.locks.ReentrantLock
import javax.swing.SwingUtilities
import kotlin.concurrent.withLock

/**
 * Runs MCP tool bodies on the MagicDraw UI thread (Swing EDT).
 *
 * Spike rule: every tool body, read or write, runs on the EDT through [SwingUtilities.invokeAndWait]. This keeps the
 * Ktor coroutine threads away from the model and lets MagicDraw's own threading assumptions hold. Writes are
 * additionally serialized with a lock so two concurrent agents cannot interleave sessions.
 *
 * Trade-off (documented in MCP_SERVER_DESIGN.md in this package): long tool calls freeze the UI for their duration.
 */
object ModelThread {
    private val writeLock = ReentrantLock()

    suspend fun <T> read(block: () -> T): T = withContext(Dispatchers.IO) { runOnEdt(block) }

    suspend fun <T> write(block: () -> T): T = withContext(Dispatchers.IO) { writeLock.withLock { runOnEdt(block) } }

    fun <T> runOnEdt(block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return block()
        var outcome: Result<T>? = null
        SwingUtilities.invokeAndWait { outcome = runCatching(block) }
        return checkNotNull(outcome) { "EDT task did not run" }.getOrThrow()
    }
}
