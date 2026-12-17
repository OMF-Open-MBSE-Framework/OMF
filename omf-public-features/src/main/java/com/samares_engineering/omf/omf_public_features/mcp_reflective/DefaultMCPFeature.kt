/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_public_features.mcp_reflective

/** Default MCP feature aggregating discovered OMF capabilities and exposing them on HTTP. */
class DefaultMCPFeature : MCPFeature(FEATURE_NAME) {

    override fun onRegistering() {
        MCPHttpServer.start(this, MCPHttpServer.DEFAULT_PORT)
    }

    override fun onUnregistering() {
        MCPHttpServer.stop(this)
    }

    companion object {
        const val FEATURE_NAME = "OMF MCP"
    }
}
