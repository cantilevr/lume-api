package com.lumeserve.api.account.events

import com.lumeserve.api.platform.event.AccountEvent
import com.lumeserve.api.platform.event.EventHeader
import com.lumeserve.api.shared.Language

data class LanguagesChanged(
    override val header: EventHeader,
    val removed: List<Language>,
) : AccountEvent(header)
