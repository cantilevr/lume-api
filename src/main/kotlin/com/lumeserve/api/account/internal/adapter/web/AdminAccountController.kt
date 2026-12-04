package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.command.InviteOwner
import com.lumeserve.api.account.internal.core.application.command.TurnProductOff
import com.lumeserve.api.account.internal.core.application.command.TurnProductOn
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.Products
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.SharedErrors
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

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

    @PutMapping("/admin/accounts/{accountId}/products/{product}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Sends(TurnProductOn.Command::class)
    @Refuses(
        AccountErrors.ACCOUNT_NOT_FOUND,
        AccountErrors.PRODUCT_REQUIRED,
        AccountErrors.PRODUCT_INVALID,
    )
    fun turnProductOn(
        @PathVariable accountId: UUID,
        @Parameter(schema = Schema(ref = PRODUCT_SCHEMA))
        @PathVariable
        product: String,
    ) = dispatcher.send(TurnProductOn.Command(AccountId(accountId), productOf(product)))

    @DeleteMapping("/admin/accounts/{accountId}/products/{product}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Sends(TurnProductOff.Command::class)
    @Refuses(
        AccountErrors.ACCOUNT_NOT_FOUND,
        AccountErrors.PRODUCT_REQUIRED,
        AccountErrors.PRODUCT_INVALID,
    )
    fun turnProductOff(
        @PathVariable accountId: UUID,
        @Parameter(schema = Schema(ref = PRODUCT_SCHEMA))
        @PathVariable
        product: String,
    ) = dispatcher.send(TurnProductOff.Command(AccountId(accountId), productOf(product)))

    private fun productOf(raw: String): Module {
        val fields = Fields()
        val product = fields.field("product") { Products.of(raw) }
        fields.orThrow()
        return checkNotNull(product)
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

    private companion object {
        const val PRODUCT_SCHEMA = "#/components/schemas/account.product"
    }
}
