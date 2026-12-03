package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.command.InviteOwner
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.Products
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.SharedErrors
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
class AdminAccountController(
    private val dispatcher: Dispatcher,
) {
    @PostMapping("/admin/invites", produces = [MediaType.APPLICATION_JSON_VALUE])
    @ResponseStatus(HttpStatus.CREATED)
    @Sends(InviteOwner.Command::class)
    @Refuses(
        SharedErrors.EMAIL_REQUIRED,
        SharedErrors.EMAIL_TOO_LONG,
        SharedErrors.EMAIL_INVALID,
        PersonName.TOO_LONG,
        PersonName.REQUIRED,
        SharedErrors.LANGUAGE_INVALID,
        AccountErrors.NAME_TOO_LONG,
        AccountErrors.NAME_REQUIRED,
        AccountErrors.PRODUCT_REQUIRED,
        AccountErrors.PRODUCT_INVALID,
        AccountErrors.INVITE_IN_PROGRESS,
    )
    fun inviteOwner(
        @RequestBody request: InviteRequest,
    ): InvitedResponse =
        dispatcher.send(commandOf(request)).let { invited ->
            InvitedResponse(
                invited.account.value.toString(),
                invited.created,
                invited.products.map { it.key }.sorted(),
            )
        }

    private fun commandOf(request: InviteRequest): InviteOwner.Command {
        val fields = Fields()
        val person = request.person
        val account = request.account
        val email = fields.field("person.email") { Email.of(person.email) }
        val ownerName = person.name.ifSent { fields.field("person.name") { PersonName.of(it) } }
        val language = fields.field("person.language") { languageOf(person.language) }
        val accountName =
            account?.name.ifSent { fields.field("account.name") { AccountName.of(it) } }
        val products =
            account?.products.orEmpty().mapIndexedNotNull { i, key ->
                fields.field("account.products[$i]") { Products.of(key) }
            }
        fields.orThrow()
        return InviteOwner.Command(
            checkNotNull(email),
            ownerName,
            checkNotNull(language),
            accountName,
            products.toSet(),
        )
    }

    private fun languageOf(raw: String?): Language =
        when {
            raw == null -> Language.PT
            raw.isBlank() -> throw InvalidValue(SharedErrors.LANGUAGE_INVALID)
            else -> Language.of(raw)
        }

    private fun <T : Any> String?.ifSent(build: (String) -> T?): T? =
        this?.takeIf { it.isNotBlank() }?.let(build)
}
