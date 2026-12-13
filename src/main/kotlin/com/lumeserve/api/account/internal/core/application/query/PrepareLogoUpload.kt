package com.lumeserve.api.account.internal.core.application.query

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.files.Upload
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class PrepareLogoUpload(
    private val logos: LogoFiles,
) : QueryUseCase<PrepareLogoUpload.Query, Upload> {
    override val permission = AccountPermissions.LOGO_UPLOAD

    override fun execute(input: Query): Upload =
        logos.prepareUpload(input.account, input.contentType, input.size)

    data class Query(
        override val account: AccountId,
        val contentType: String,
        val size: Long,
    ) : PlatformQuery<Upload>,
        ForAccount
}
