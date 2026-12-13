package com.lumeserve.api.cellar.internal.core.application.command

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.WineStore
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class UnpublishWine(
    private val store: WineStore,
    private val intake: FileIntake,
) : CommandUseCase<UnpublishWine.Command, WineView> {
    override val permission = CellarPermissions.WINES_UNPUBLISH

    override fun execute(input: Command): WineView {
        val record = store.unpublish(input.account, input.wine, input.version)
        return WineView.from(
            record,
            sheetUrl = record.wine.sheet?.let { intake.publicUrl(it).toString() },
        )
    }

    data class Command(
        override val account: AccountId,
        val wine: ListingId,
        val version: Long,
    ) : PlatformCommand<WineView>,
        ForAccount
}
