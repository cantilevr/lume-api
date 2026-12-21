package com.lumeserve.api.notification.internal.core.application.command

import com.lumeserve.api.identity.IssuedLink
import com.lumeserve.api.identity.LinkPurpose
import com.lumeserve.api.identity.PersonSummary
import com.lumeserve.api.notification.internal.core.application.permission.NotificationPermissions
import com.lumeserve.api.notification.internal.core.application.port.EmailSender
import com.lumeserve.api.notification.internal.core.application.service.EmailComposer
import com.lumeserve.api.notification.internal.core.application.service.LinkIssuer
import com.lumeserve.api.notification.internal.core.application.service.Recipients
import com.lumeserve.api.notification.internal.core.domain.EmailKind
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Component
import java.util.UUID
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class SendSignInEmail(
    private val links: LinkIssuer,
    private val recipients: Recipients,
    private val composer: EmailComposer,
    private val sender: EmailSender,
) : CommandUseCase<SendSignInEmail.Command, Unit> {
    override val permission = NotificationPermissions.SIGN_IN_EMAILS_SEND

    override fun execute(input: Command) {
        val issued = links.issue(input.link) ?: return
        val person = recipients.person(input.person)
        sender.send(compose(input, person, issued))
    }

    private fun compose(
        input: Command,
        person: PersonSummary,
        issued: IssuedLink,
    ): OutgoingEmail =
        composer.compose(
            kindOf(input.purpose),
            person,
            valuesFor(input, person),
            issued,
            input.authorization,
        )

    private fun valuesFor(
        input: Command,
        person: PersonSummary,
    ): Map<String, String> {
        val name = mapOf("name" to person.name.value)
        return when (input.purpose) {
            LinkPurpose.SIGN_IN -> name
            LinkPurpose.INVITE -> name + ("accountName" to accountNameOf(input))
        }
    }

    private fun accountNameOf(input: Command): String =
        recipients.accountName(checkNotNull(input.account) { "An invite names its account" })

    private fun kindOf(purpose: LinkPurpose): EmailKind =
        when (purpose) {
            LinkPurpose.SIGN_IN -> EmailKind.SIGN_IN
            LinkPurpose.INVITE -> EmailKind.INVITE
        }

    data class Command(
        val person: PersonId,
        val link: MagicLinkId,
        val purpose: LinkPurpose,
        val account: AccountId?,
        val authorization: UUID?,
    ) : PlatformCommand<Unit>
}
