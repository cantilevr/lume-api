package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.command.ChangeAccountDetails
import com.lumeserve.api.account.internal.core.application.command.ChangeLanguages
import com.lumeserve.api.account.internal.core.application.command.ChangeLogo
import com.lumeserve.api.account.internal.core.application.command.ClaimAddress
import com.lumeserve.api.account.internal.core.application.command.RemoveLogo
import com.lumeserve.api.account.internal.core.application.query.GetAccount
import com.lumeserve.api.account.internal.core.application.query.ListMyAccounts
import com.lumeserve.api.account.internal.core.application.query.PrepareLogoUpload
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.PublicAddress
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.platform.web.PageResponse
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.platform.web.UploadResponse
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Languages
import com.lumeserve.api.shared.SharedErrors
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
class AccountController(
    private val dispatcher: Dispatcher,
) {
    @GetMapping("/accounts", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ListMyAccounts.Query::class)
    @Refuses(PlatformErrors.PAGING_LIMIT_INVALID, PlatformErrors.PAGING_CURSOR_INVALID)
    fun listMyAccounts(
        @RequestParam(required = false) after: String?,
        @Parameter(
            schema =
                Schema(
                    type = "integer",
                    format = "int32",
                    minimum = PageRequest.MIN_LIMIT.toString(),
                    maximum = PageRequest.MAX_LIMIT.toString(),
                    defaultValue = PageRequest.DEFAULT_LIMIT.toString(),
                ),
        )
        @RequestParam(required = false)
        limit: Int?,
    ): PageResponse<AccountResponse> =
        PageResponse.of(
            dispatcher.ask(ListMyAccounts.Query(PageRequest.of(after, limit))),
            AccountResponse::of,
        )

    @GetMapping("/accounts/{accountId}", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(GetAccount.Query::class)
    @Refuses(AccountErrors.ACCOUNT_NOT_FOUND)
    fun getAccount(
        @PathVariable accountId: UUID,
    ): AccountResponse = AccountResponse.of(dispatcher.ask(GetAccount.Query(AccountId(accountId))))

    @PatchMapping("/accounts/{accountId}", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ChangeAccountDetails.Command::class)
    @Refuses(
        AccountErrors.NAME_TOO_LONG,
        AccountErrors.NAME_REQUIRED,
        AccountErrors.WHATSAPP_INVALID,
        PlatformErrors.CONFLICT_STALE,
        AccountErrors.ACCOUNT_NOT_FOUND,
    )
    fun changeAccountDetails(
        @PathVariable accountId: UUID,
        @RequestBody request: ChangeAccountDetailsRequest,
    ): AccountResponse {
        val fields = Fields()
        val name = fields.change("name", request.name) { AccountName.of(it) }
        val whatsapp = fields.change("whatsapp", request.whatsapp) { it?.let(PhoneNumber::of) }
        fields.orThrow()
        val command =
            ChangeAccountDetails.Command(
                AccountId(accountId),
                request.version,
                checkNotNull(name),
                checkNotNull(whatsapp),
            )
        return AccountResponse.of(dispatcher.send(command))
    }

    @PostMapping("/accounts/{accountId}/logo/upload", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(PrepareLogoUpload.Query::class)
    @Refuses(AccountErrors.LOGO_WRONG_TYPE, AccountErrors.LOGO_TOO_LARGE)
    fun prepareLogoUpload(
        @PathVariable accountId: UUID,
        @RequestBody request: PrepareLogoUploadRequest,
    ): UploadResponse =
        UploadResponse.of(
            dispatcher.ask(
                PrepareLogoUpload.Query(AccountId(accountId), request.contentType, request.size),
            ),
        )

    @PutMapping("/accounts/{accountId}/logo", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ChangeLogo.Command::class)
    @Refuses(
        AccountErrors.LOGO_NOT_UPLOADED,
        AccountErrors.LOGO_WRONG_TYPE,
        AccountErrors.LOGO_TOO_LARGE,
        PlatformErrors.CONFLICT_STALE,
        AccountErrors.ACCOUNT_NOT_FOUND,
        PlatformErrors.SERVER_UNAVAILABLE,
    )
    fun changeLogo(
        @PathVariable accountId: UUID,
        @RequestBody request: ChangeLogoRequest,
    ): AccountResponse =
        AccountResponse.of(
            dispatcher.send(
                ChangeLogo.Command(AccountId(accountId), request.version, FileKey(request.key)),
            ),
        )

    @DeleteMapping("/accounts/{accountId}/logo", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(RemoveLogo.Command::class)
    @Refuses(PlatformErrors.CONFLICT_STALE, AccountErrors.ACCOUNT_NOT_FOUND)
    fun removeLogo(
        @PathVariable accountId: UUID,
        @RequestParam version: Long,
    ): AccountResponse =
        AccountResponse.of(dispatcher.send(RemoveLogo.Command(AccountId(accountId), version)))

    @PutMapping("/accounts/{accountId}/address", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ClaimAddress.Command::class)
    @Refuses(
        AccountErrors.ADDRESS_INVALID,
        AccountErrors.ADDRESS_RESERVED,
        AccountErrors.ADDRESS_TAKEN,
        AccountErrors.ACCOUNT_NOT_FOUND,
    )
    fun claimAddress(
        @PathVariable accountId: UUID,
        @RequestBody request: ClaimAddressRequest,
    ): AccountResponse {
        val fields = Fields()
        val address = fields.field("address") { PublicAddress.of(request.address) }
        fields.orThrow()
        val command = ClaimAddress.Command(AccountId(accountId), checkNotNull(address))
        return AccountResponse.of(dispatcher.send(command))
    }

    @PutMapping("/accounts/{accountId}/languages", produces = [MediaType.APPLICATION_JSON_VALUE])
    @Sends(ChangeLanguages.Command::class)
    @Refuses(
        SharedErrors.LANGUAGES_REQUIRED,
        SharedErrors.LANGUAGES_DUPLICATE,
        SharedErrors.LANGUAGE_INVALID,
        PlatformErrors.CONFLICT_STALE,
        AccountErrors.ACCOUNT_NOT_FOUND,
    )
    fun changeLanguages(
        @PathVariable accountId: UUID,
        @RequestBody request: ChangeLanguagesRequest,
    ): AccountResponse {
        val fields = Fields()
        val each =
            request.languages.mapIndexedNotNull { i, key ->
                fields.field("languages[$i]") { languageOf(key) }
            }
        val languages =
            if (each.size == request.languages.size) {
                fields.field("languages") { Languages.of(each) }
            } else {
                null
            }
        fields.orThrow()
        val command =
            ChangeLanguages.Command(AccountId(accountId), request.version, checkNotNull(languages))
        return AccountResponse.of(dispatcher.send(command))
    }

    private fun languageOf(key: String): Language =
        if (key.isBlank()) throw InvalidValue(SharedErrors.LANGUAGE_INVALID) else Language.of(key)
}
