package com.lumeserve.api.notification.internal.core.domain

import com.lumeserve.api.shared.Email
import com.lumeserve.api.shared.MagicLinkId
import java.time.Instant
import java.time.temporal.ChronoUnit

data class OutgoingEmail(
    val to: Email,
    val subject: String,
    val html: String,
    val text: String,
    val link: MagicLinkId,
    val issuedAt: Instant,
) {
    fun idempotencyKey(): String =
        "sign-in-email:${link.value}:${ChronoUnit.MICROS.between(Instant.EPOCH, issuedAt)}"

    override fun toString() = "OutgoingEmail(link=$link, issuedAt=$issuedAt)"
}
