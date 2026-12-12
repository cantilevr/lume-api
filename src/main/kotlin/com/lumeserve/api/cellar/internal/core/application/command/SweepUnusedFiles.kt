package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineReader
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class SweepUnusedFiles(
    private val reader: WineReader,
    private val files: FileIntake,
) : CommandUseCase<SweepUnusedFiles.Command, Unit> {
    override val permission = CellarPermissions.FILES_SWEEP

    override fun execute(input: Command) {
        val inUse = reader.filesInUse(input.account)
        files.delete(files.unused(input.account, Module.CELLAR, inUse))
    }

    data class Command(
        override val account: AccountId,
    ) : PlatformCommand<Unit>,
        ForAccount
}
