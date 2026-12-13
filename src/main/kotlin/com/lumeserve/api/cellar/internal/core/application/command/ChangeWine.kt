package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineStore
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.listing.ListingInput
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class ChangeWine(
    private val store: WineStore,
    private val intake: FileIntake,
) : CommandUseCase<ChangeWine.Command, WineView> {
    override val permission = CellarPermissions.WINES_CHANGE

    override fun execute(input: Command): WineView {
        val record =
            try {
                store.change(input.account, input.wine, input.version, input.facts, input.listing)
            } catch (invalid: Invalid) {
                throw ListingFields.onRequest(invalid)
            }
        return WineView.from(
            record,
            sheetUrl = record.wine.sheet?.let { intake.publicUrl(it).toString() },
        )
    }

    data class Command(
        override val account: AccountId,
        val wine: ListingId,
        val version: Long,
        val facts: WineFacts,
        val listing: ListingInput,
    ) : PlatformCommand<WineView>,
        ForAccount
}
