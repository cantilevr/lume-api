package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountReader
import com.lumeserve.api.account.internal.core.application.service.AccountStore
import com.lumeserve.api.account.internal.core.domain.AccountName
import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Component
import java.time.Clock
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class InviteOwner(
    private val reader: AccountReader,
    private val store: AccountStore,
    private val clock: Clock,
) : CommandUseCase<InviteOwner.Command, InviteOwner.Invited> {
    override val permission = AccountPermissions.OWNERS_INVITE

    override fun execute(input: Command): Invited {
        val owned = reader.accountOwnedBy(input.email)
        if (owned == null && input.accountName == null) refuseNoAccountName()
        return store.invite(owned ?: AccountId.new(clock), input, expectsNew = owned == null)
    }

    private fun refuseNoAccountName(): Nothing =
        throw Invalid(
            listOf(FieldError(ACCOUNT_NAME_FIELD, ErrorCode(AccountErrors.NAME_REQUIRED))),
        )

    data class Command(
        val email: Email,
        val ownerName: PersonName?,
        val language: Language,
        val accountName: AccountName?,
        val products: Set<Module>,
    ) : PlatformCommand<Invited>

    data class Invited(
        val account: AccountId,
        val created: Boolean,
        val products: Set<Module>,
    )

    private companion object {
        const val ACCOUNT_NAME_FIELD = "account.name"
    }
}
