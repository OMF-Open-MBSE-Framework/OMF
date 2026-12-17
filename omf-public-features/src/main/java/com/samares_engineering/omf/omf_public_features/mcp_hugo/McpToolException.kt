package com.samares_engineering.omf.omf_public_features.mcp_hugo

/**
 * Error whose message is meant for the MCP client (the agent). Tool handlers throw it for expected failures
 * (unknown id, no project open, locked element...). The message is returned as an `isError` tool result.
 */
class McpToolException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
