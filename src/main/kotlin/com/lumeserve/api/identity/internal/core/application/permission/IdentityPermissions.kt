package com.lumeserve.api.identity.internal.core.application.permission

import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.shared.Module

object IdentityPermissions : DeclaredPermissions {
    val SIGN_IN_LINKS_REQUEST = Permission(Module.IDENTITY, "sign-in-links", "request")
    val SESSIONS_OPEN = Permission(Module.IDENTITY, "sessions", "open")
    val SESSIONS_END = Permission(Module.IDENTITY, "sessions", "end")
    val ME_VIEW = Permission(Module.IDENTITY, "me", "view")
    val ME_CHANGE_LANGUAGE = Permission(Module.IDENTITY, "me", "change-language")
    val LINKS_DELETE_DEAD = Permission(Module.IDENTITY, "links", "delete-dead")
    val SESSIONS_DELETE_ENDED = Permission(Module.IDENTITY, "sessions", "delete-ended")
    val OAUTH_CLIENTS_REGISTER = Permission(Module.IDENTITY, "oauth-clients", "register")
    val AUTHORIZATIONS_START = Permission(Module.IDENTITY, "authorizations", "start")
    val AUTHORIZATIONS_VIEW = Permission(Module.IDENTITY, "authorizations", "view")
    val AUTHORIZATIONS_DENY = Permission(Module.IDENTITY, "authorizations", "deny")
    val AGENTS_CONNECT = Permission(Module.IDENTITY, "agents", "connect")
    val OAUTH_TOKENS_ISSUE = Permission(Module.IDENTITY, "oauth-tokens", "issue")
    val OAUTH_TOKENS_REVOKE = Permission(Module.IDENTITY, "oauth-tokens", "revoke")
    val AGENTS_LIST = Permission(Module.IDENTITY, "agents", "list")
    val AGENTS_DISCONNECT = Permission(Module.IDENTITY, "agents", "disconnect")
    val OAUTH_DATA_DELETE_DEAD = Permission(Module.IDENTITY, "oauth-data", "delete-dead")
    val CONNECTIONS_DELETE_ENDED = Permission(Module.IDENTITY, "connections", "delete-ended")

    override val roles = setOf(AGENTS_CONNECT, AGENTS_LIST, AGENTS_DISCONNECT)

    override val anonymous =
        setOf(
            SIGN_IN_LINKS_REQUEST,
            SESSIONS_OPEN,
            OAUTH_CLIENTS_REGISTER,
            AUTHORIZATIONS_START,
            OAUTH_TOKENS_ISSUE,
            OAUTH_TOKENS_REVOKE,
        )
    override val person =
        setOf(SESSIONS_END, ME_VIEW, ME_CHANGE_LANGUAGE, AUTHORIZATIONS_VIEW, AUTHORIZATIONS_DENY)
    override val system =
        setOf(
            LINKS_DELETE_DEAD,
            SESSIONS_DELETE_ENDED,
            OAUTH_DATA_DELETE_DEAD,
            CONNECTIONS_DELETE_ENDED,
        )
}
