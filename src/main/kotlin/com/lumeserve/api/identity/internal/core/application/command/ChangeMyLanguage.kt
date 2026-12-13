package com.lumeserve.api.identity.internal.core.application.command

import com.lumeserve.api.identity.internal.core.application.permission.IdentityPermissions
import com.lumeserve.api.identity.internal.core.application.service.PersonStore
import com.lumeserve.api.identity.internal.core.application.view.MeView
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.web.Change
import com.lumeserve.api.shared.Language
import com.lumeserve.api.shared.PersonId
import org.springframework.stereotype.Component
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class ChangeMyLanguage(
    private val store: PersonStore,
) : CommandUseCase<ChangeMyLanguage.Command, MeView> {
    override val permission = IdentityPermissions.ME_CHANGE_LANGUAGE

    override fun execute(input: Command) =
        MeView.from(store.changeLanguage(input.person, input.language))

    data class Command(
        val person: PersonId,
        val language: Change<Language>,
    ) : PlatformCommand<MeView>
}
