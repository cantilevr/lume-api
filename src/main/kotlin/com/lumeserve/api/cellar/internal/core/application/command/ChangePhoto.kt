package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.FileRefusals
import com.lumeserve.api.cellar.internal.core.application.service.WineStore
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.listing.ListingApi
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class ChangePhoto(
    private val store: WineStore,
    private val intake: FileIntake,
    private val listings: ListingApi,
) : CommandUseCase<ChangePhoto.Command, WineView> {
    override val permission = CellarPermissions.PHOTOS_CHANGE

    override fun execute(input: Command): WineView {
        val key =
            FileRefusals.onField({ KEY }) {
                intake.accept(input.account, Module.LISTING, input.pendingKey, listings.photoRules)
            }
        val record = store.changePhoto(input.account, input.wine, input.version, key)
        return WineView.from(
            record,
            sheetUrl = record.wine.sheet?.let { intake.publicUrl(it).toString() },
        )
    }

    data class Command(
        override val account: AccountId,
        val wine: ListingId,
        val version: Long,
        val pendingKey: FileKey,
    ) : PlatformCommand<WineView>,
        ForAccount

    private companion object {
        const val KEY = "key"
    }
}
