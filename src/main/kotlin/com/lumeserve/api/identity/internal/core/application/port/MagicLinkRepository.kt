package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.MagicLinkId
import com.lumeserve.api.identity.internal.core.domain.MagicLink
import com.lumeserve.api.shared.PersonId

interface MagicLinkRepository {
    fun find(id: MagicLinkId): MagicLink?

    fun linksOf(person: PersonId): List<MagicLink>

    fun insert(link: MagicLink)

    fun update(link: MagicLink): Boolean
}
