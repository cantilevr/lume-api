package com.lumeserve.api.notification.internal.core.application.service

import com.lumeserve.api.identity.IssuedLink
import com.lumeserve.api.identity.PersonSummary
import com.lumeserve.api.notification.internal.core.application.port.EmailTemplates
import com.lumeserve.api.notification.internal.core.domain.EmailKind
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class EmailComposer(
    private val templates: EmailTemplates,
    private val signInPage: SignInPage,
) {
    fun compose(
        kind: EmailKind,
        to: PersonSummary,
        values: Map<String, String>,
        issuedLink: IssuedLink,
        authorization: UUID?,
    ): OutgoingEmail {
        val link = linkTo(issuedLink, authorization)
        val rendered = templates.render(kind, to.language, values + ("link" to link))
        return OutgoingEmail(
            to.email,
            rendered.subject,
            rendered.html,
            rendered.text,
            issuedLink.link,
            issuedLink.issuedAt,
        )
    }

    private fun linkTo(
        issuedLink: IssuedLink,
        authorization: UUID?,
    ): String {
        val returnTo = authorization?.let { "?authorization=$it" }.orEmpty()
        return "${signInPage.signInUrl}$returnTo#token=${issuedLink.token}"
    }
}
