package com.lumeserve.api.cellar.internal.core.application.query

import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.FileRefusals
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.files.FileIntake
import com.lumeserve.api.platform.files.Upload
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class PrepareSheetUpload(
    private val intake: FileIntake,
) : QueryUseCase<PrepareSheetUpload.Query, Upload> {
    override val permission = CellarPermissions.SHEETS_UPLOAD

    override fun execute(input: Query): Upload =
        FileRefusals.onField({ if (it == CellarErrors.SHEET_WRONG_TYPE) CONTENT_TYPE else SIZE }) {
            intake.prepareUpload(input.account, Wine.SHEET_RULES, input.contentType, input.size)
        }

    data class Query(
        override val account: AccountId,
        val wine: ListingId,
        val contentType: String,
        val size: Long,
    ) : PlatformQuery<Upload>,
        ForAccount

    private companion object {
        const val CONTENT_TYPE = "contentType"
        const val SIZE = "size"
    }
}
