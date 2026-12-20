package com.lumeserve.api.platform.security

object AgentCalls {
    const val MCP = "/mcp"
    const val OAUTH = "/oauth/**"
    const val WELL_KNOWN = "/.well-known/**"
    val OPEN_TO_ANY_ORIGIN =
        listOf(MCP, "/oauth/token", "/oauth/register", "/oauth/revoke", WELL_KNOWN)
}
