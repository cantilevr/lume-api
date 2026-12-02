package com.lumeserve.api.notification.internal.core.application.service

import com.lumeserve.api.identity.IssuedLink
import com.lumeserve.api.notification.internal.core.application.port.EmailTemplates
import com.lumeserve.api.notification.internal.core.domain.EmailKind
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import org.springframework.stereotype.Service

@Service
class EmailComposer(
    private val templates: EmailTemplates,
    private val signInPage: SignInPage,
) {
    fun compose(
        kind: EmailKind,
        language: Language,
        values: Map<String, String>,
        to: Email,
        issuedLink: IssuedLink,
    ): OutgoingEmail {
        val rendered = templates.render(kind, language, values + ("link" to linkTo(issuedLink)))
        return OutgoingEmail(
            to,
            rendered.subject,
            rendered.html,
            rendered.text,
            issuedLink.link,
            issuedLink.issuedAt,
        )
    }

    private fun linkTo(issuedLink: IssuedLink): String =
        "${signInPage.signInUrl}#token=${issuedLink.token}"
}
