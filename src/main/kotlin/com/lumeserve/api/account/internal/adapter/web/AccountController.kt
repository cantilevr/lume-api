package com.lumeserve.api.account.internal.adapter.web

import com.lumeserve.api.account.internal.core.application.command.ChangeAccountDetails
import com.lumeserve.api.account.internal.core.application.query.GetAccount
import com.lumeserve.api.account.internal.core.application.query.ListMyAccounts
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.PhoneNumber
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.error.Fields
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.platform.web.PageResponse
import com.lumeserve.api.platform.web.Refuses
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.AccountId
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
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
}
