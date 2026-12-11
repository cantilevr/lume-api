package com.lumeserve.api.cellar.events

import com.lumeserve.api.platform.event.AccountEvent
import com.lumeserve.api.platform.event.EventHeader
import com.lumeserve.api.shared.ListingId

data class WineUnpublished(
    override val header: EventHeader,
    val wine: ListingId,
) : AccountEvent(header)
