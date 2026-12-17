/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_public_features.mcp_reflective

import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

/**
 * Long project operations (SysML template, open) run on the EDT and can exceed MCP client timeouts.
 * Callers pass `async: true` (default for createSysML / create / open) to get an immediate acceptance
 * payload, then poll [snapshot] via `project/getCurrent` or `project/getAsyncStatus`.
 */
internal object McpAsyncProjectWork {

    enum class Phase { IDLE, RUNNING, SUCCEEDED, FAILED }

    data class Record(
        val phase: Phase,
        val operation: String,
        val expectedTitle: String?,
        val expectedFilePath: String?,
        val startedAtMs: Long,
        val finishedAtMs: Long? = null,
        val result: Map<String, Any?>? = null,
        val error: String? = null
    )

    private val current = AtomicReference(Record(Phase.IDLE, "", null, null, 0L))

    fun snapshot(): Map<String, Any?>? {
        val record = current.get()
        if (record.phase == Phase.IDLE) return null
        return describe(record)
    }

    fun isRunning(): Boolean = current.get().phase == Phase.RUNNING

    /** Project is open and usable while save (or the rest of [work]) may still be on the EDT. */
    fun publish(summary: Map<String, Any?>) {
        current.updateAndGet { record ->
            if (record.phase != Phase.RUNNING) record else record.copy(result = summary)
        }
    }

    fun start(
        operation: String,
        expectedTitle: String?,
        expectedFilePath: String?,
        work: () -> Map<String, Any?>
    ): Map<String, Any?> {
        val running = current.get()
        if (running.phase == Phase.RUNNING) {
            if (running.result != null) {
                return openedView(running)
            }
            return acceptance(running.operation, running.expectedTitle, running.expectedFilePath)
        }
        val startedAt = System.currentTimeMillis()
        current.set(
            Record(
                phase = Phase.RUNNING,
                operation = operation,
                expectedTitle = expectedTitle,
                expectedFilePath = expectedFilePath,
                startedAtMs = startedAt
            )
        )
        SwingUtilities.invokeLater {
            try {
                val outcome = work()
                current.set(
                    Record(
                        phase = Phase.SUCCEEDED,
                        operation = operation,
                        expectedTitle = expectedTitle,
                        expectedFilePath = expectedFilePath,
                        startedAtMs = startedAt,
                        finishedAtMs = System.currentTimeMillis(),
                        result = outcome
                    )
                )
            } catch (thrown: Throwable) {
                val message = thrown.message ?: thrown.javaClass.simpleName
                val published = current.get().takeIf { it.phase == Phase.RUNNING }?.result
                current.set(
                    Record(
                        phase = Phase.FAILED,
                        operation = operation,
                        expectedTitle = expectedTitle,
                        expectedFilePath = expectedFilePath,
                        startedAtMs = startedAt,
                        finishedAtMs = System.currentTimeMillis(),
                        result = published,
                        error = message
                    )
                )
            }
        }
        return acceptance(operation, expectedTitle, expectedFilePath)
    }

    fun acceptance(
        operation: String,
        expectedTitle: String?,
        expectedFilePath: String?
    ): Map<String, Any?> =
        linkedMapOf(
            "status" to "accepted",
            "ready" to false,
            "operation" to operation,
            "expectedTitle" to expectedTitle,
            "expectedFilePath" to expectedFilePath,
            "pollWith" to listOf("project/getCurrent", "project/getAsyncStatus"),
            "hint" to
                "Work continues on the MagicDraw UI thread. getAsyncStatus.ready becomes true when the project is open."
        )

    private fun describe(record: Record): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>(
            "phase" to record.phase.name,
            "operation" to record.operation,
            "expectedTitle" to record.expectedTitle,
            "expectedFilePath" to record.expectedFilePath,
            "startedAtMs" to record.startedAtMs,
            "finishedAtMs" to record.finishedAtMs,
            "ready" to (
                record.phase == Phase.SUCCEEDED ||
                    (record.phase == Phase.RUNNING && record.result != null)
                ),
            "running" to (record.phase == Phase.RUNNING)
        )
        when (record.phase) {
            Phase.SUCCEEDED, Phase.RUNNING -> if (record.result != null) map["project"] = record.result
            Phase.FAILED -> {
                map["error"] = record.error
                if (record.result != null) map["project"] = record.result
            }
            Phase.IDLE -> Unit
        }
        return map
    }

    private fun openedView(record: Record): Map<String, Any?> {
        val summary = linkedMapOf<String, Any?>()
        record.result?.let { summary.putAll(it) }
        summary["ready"] = true
        summary["status"] = "complete"
        summary["async"] = describe(record)
        return summary
    }
}
