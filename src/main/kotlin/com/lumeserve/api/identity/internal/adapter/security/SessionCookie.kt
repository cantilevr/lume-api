package com.lumeserve.api.identity.internal.adapter.security

import com.lumeserve.api.identity.internal.core.domain.Session
import com.lumeserve.api.identity.internal.core.domain.Token
import jakarta.servlet.http.HttpServletRequest
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.http.ResponseCookie
import java.time.Duration

@ConfigurationProperties("lume.web")
class SessionCookie(
    private val cookieDomain: String?,
) {
    fun opened(token: Token): String = cookie(token.value, Session.LIFETIME)

    fun cleared(): String = cookie("", Duration.ZERO)

    fun valueOf(request: HttpServletRequest): String? =
        request.cookies?.firstOrNull { it.name == NAME }?.value

    private fun cookie(
        value: String,
        maxAge: Duration,
    ): String =
        ResponseCookie
            .from(NAME, value)
            .httpOnly(true)
            .secure(true)
            .sameSite("Lax")
            .path("/")
            .domain(cookieDomain?.takeIf { it.isNotBlank() })
            .maxAge(maxAge)
            .build()
            .toString()

    companion object {
        const val NAME = "lume_session"
    }
}
