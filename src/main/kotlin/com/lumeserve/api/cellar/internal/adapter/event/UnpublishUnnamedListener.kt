package com.lumeserve.api.cellar.internal.adapter.event

import com.lumeserve.api.account.events.LanguagesChanged
import com.lumeserve.api.cellar.internal.core.application.command.UnpublishUnnamed
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.event.Listener
import org.springframework.stereotype.Component

@Component
class UnpublishUnnamedListener(
    private val dispatcher: Dispatcher,
) {
    @Listener(NAME)
    fun on(event: LanguagesChanged) {
        if (event.removed.isEmpty()) return
        dispatcher.send(
            UnpublishUnnamed.Command(checkNotNull(event.header.accountId), event.removed),
        )
    }

    companion object {
        const val NAME = "cellar:unpublish-unnamed"
    }
}
