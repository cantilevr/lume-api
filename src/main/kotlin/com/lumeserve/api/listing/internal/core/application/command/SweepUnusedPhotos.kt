package com.lumeserve.api.listing.internal.core.application.command

import com.lumeserve.api.listing.internal.core.application.permission.ListingPermissions
import com.lumeserve.api.listing.internal.core.application.service.ListingReader
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class SweepUnusedPhotos(
    private val reader: ListingReader,
    private val files: FileIntake,
) : CommandUseCase<SweepUnusedPhotos.Command, Unit> {
    override val permission = ListingPermissions.PHOTOS_SWEEP

    override fun execute(input: Command) {
        val inUse = reader.photosInUse(input.account)
        files.delete(files.unused(input.account, Module.LISTING, inUse))
    }

    data class Command(
        override val account: AccountId,
    ) : PlatformCommand<Unit>,
        ForAccount
}
