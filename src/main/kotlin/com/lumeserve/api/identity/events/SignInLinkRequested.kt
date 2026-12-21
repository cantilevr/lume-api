package com.lumeserve.api.identity.events

import com.lumeserve.api.identity.LinkPurpose
import com.lumeserve.api.platform.event.Event
import com.lumeserve.api.platform.event.EventHeader
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId
import java.util.UUID

data class SignInLinkRequested(
    override val header: EventHeader,
    val person: PersonId,
    val link: MagicLinkId,
    val purpose: LinkPurpose,
    val account: AccountId?,
    val authorization: UUID?,
) : Event
