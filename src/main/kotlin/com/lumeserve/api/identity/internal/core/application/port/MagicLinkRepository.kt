package com.lumeserve.api.identity.internal.core.application.port

import com.lumeserve.api.identity.internal.core.domain.MagicLink
import com.lumeserve.api.identity.internal.core.domain.TokenHash
import com.lumeserve.api.shared.MagicLinkId
import com.lumeserve.api.shared.PersonId
import java.time.Instant

interface MagicLinkRepository {
    fun lock(id: MagicLinkId): MagicLink?

    fun findByTokenHash(hash: TokenHash): MagicLink?

    fun lockLinksOf(person: PersonId): List<MagicLink>

    fun insert(link: MagicLink)

    fun update(link: MagicLink): Boolean

    fun deleteDead(now: Instant): Int
}
