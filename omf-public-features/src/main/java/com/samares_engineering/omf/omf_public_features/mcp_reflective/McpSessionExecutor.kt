/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_public_features.mcp_reflective

import com.nomagic.magicdraw.openapi.uml.SessionManager
import com.samares_engineering.omf.omf_core_framework.utils.OMFUtils
import java.util.concurrent.Callable

/**
 * Runs model changes inside a MagicDraw session and propagates failures to MCP callers.
 * Unlike [com.samares_engineering.omf.omf_core_framework.errormanagement2.OMFBarrierExecutor],
 * exceptions are not swallowed and converted to `null`.
 */
internal object McpSessionExecutor {

    fun <T> execute(sessionName: String, block: () -> T): T {
        val project = OMFUtils.getProject()
            ?: throw IllegalStateException("No project is open")
        return SessionManager.getInstance().callInsideSession(
            project,
            sessionName,
            Callable {
                block()
            }
        )
    }
}
