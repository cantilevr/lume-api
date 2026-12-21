package com.lumeserve.api.identity.internal.core.domain.error

object IdentityErrors {
    const val EMAIL_UNKNOWN = "identity.email.unknown"
    const val LINK_TOO_SOON = "identity.link.too_soon"
    const val LINK_INVALID = "identity.link.invalid"
    const val NAME_REQUIRED = "identity.person.name.required"
    const val NAME_TOO_LONG = "identity.person.name.too_long"
    const val OAUTH_CLIENT_UNKNOWN = "identity.oauth_client.unknown"
    const val OAUTH_CLIENT_UNREADABLE = "identity.oauth_client.unreadable"
    const val OAUTH_REDIRECT_INVALID = "identity.oauth_client.redirect_invalid"
    const val OAUTH_CLIENT_NAME_INVALID = "identity.oauth_client.name_invalid"
    const val OAUTH_REDIRECTS_TOO_MANY = "identity.oauth_client.redirects_too_many"
    const val OAUTH_AUTH_METHOD_UNSUPPORTED = "identity.oauth_client.auth_method_unsupported"
    const val AUTHORIZATION_NOT_FOUND = "identity.authorization.not_found"
    const val AUTHORIZATION_EXPIRED = "identity.authorization.expired"
    const val AUTHORIZATION_ANSWERED = "identity.authorization.answered"
    const val OAUTH_REQUEST_INVALID = "identity.oauth_request.invalid"
    const val OAUTH_RESOURCE_INVALID = "identity.oauth_request.resource_invalid"
    const val OAUTH_GRANT_TYPE_UNSUPPORTED = "identity.oauth_request.grant_type_unsupported"
    const val OAUTH_CODE_INVALID = "identity.oauth_code.invalid"
    const val OAUTH_TOKEN_INVALID = "identity.oauth_token.invalid"
    const val AGENT_NOT_FOUND = "identity.agent.not_found"
}
