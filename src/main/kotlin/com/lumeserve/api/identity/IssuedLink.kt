package com.lumeserve.api.identity

import com.lumeserve.api.shared.MagicLinkId
import java.time.Instant

data class IssuedLink(
    val link: MagicLinkId,
    val token: String,
    val purpose: LinkPurpose,
    val issuedAt: Instant,
    val expiresAt: Instant,
) {
    override fun toString() =
        "IssuedLink(link=$link, purpose=$purpose, issuedAt=$issuedAt, expiresAt=$expiresAt)"
}
