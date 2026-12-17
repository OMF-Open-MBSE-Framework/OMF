package com.samares_engineering.omf.omf_public_features.mcp_hugo

import com.nomagic.magicdraw.openapi.uml.SessionManager
import com.samares_engineering.omf.omf_core_framework.listeners.ListenerManager
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils

/**
 * Wraps a model edit in one MagicDraw session and reports failures to the caller.
 *
 * Why not [com.samares_engineering.omf.omf_core_framework.errormanagement2.OMFBarrierExecutor]: the barrier swallows
 * the exception, shows it in MagicDraw's notification UI and returns `null`, so a remote MCP client would never learn
 * what went wrong. Here any throwable cancels the session (rollback) and is rethrown so the tool layer can return it
 * as an `isError` result. OMF listeners stay active by default so LockSafeFeature and live actions treat agent edits
 * exactly like user edits.
 *
 * Candidate for upstreaming into core as `OMFBarrierExecutor.executeInSessionOrThrow`.
 */
object McpSessionExecutor {

    fun <T> inSession(sessionName: String, deactivateListeners: Boolean = false, body: () -> T): T {
        val project = OMFUtils.getProject() ?: throw McpToolException("No project is open in MagicDraw.")
        val sessionManager = SessionManager.getInstance()
        if (sessionManager.isSessionCreated(project)) {
            throw McpToolException(
                "Another MagicDraw session is already open (a user action or another tool call is in progress). Retry in a moment."
            )
        }
        if (deactivateListeners) ListenerManager.getInstance().deactivateAllListeners()
        sessionManager.createSession(project, sessionName)
        try {
            val result = body()
            sessionManager.closeSession(project)
            return result
        } catch (t: Throwable) {
            if (sessionManager.isSessionCreated(project)) runCatching { sessionManager.cancelSession(project) }
            throw t
        } finally {
            if (deactivateListeners) ListenerManager.getInstance().activateAllListeners()
        }
    }
}
