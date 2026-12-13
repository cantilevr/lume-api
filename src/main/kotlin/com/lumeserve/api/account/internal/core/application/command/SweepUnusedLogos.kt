package com.lumeserve.api.account.internal.core.application.command

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountReader
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class SweepUnusedLogos(
    private val reader: AccountReader,
    private val logos: LogoFiles,
) : CommandUseCase<SweepUnusedLogos.Command, Unit> {
    override val permission = AccountPermissions.LOGOS_SWEEP

    override fun execute(input: Command) {
        val current = reader.get(input.account).logo
        logos.delete(logos.unused(input.account, current))
    }

    data class Command(
        override val account: AccountId,
    ) : PlatformCommand<Unit>,
        ForAccount
}
