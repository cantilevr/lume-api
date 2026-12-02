package com.lumeserve.api.notification.internal.adapter.resend

import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail

data class ResendEmail(
    val from: String,
    val to: List<String>,
    val subject: String,
    val html: String,
    val text: String,
) {
    override fun toString() = "ResendEmail(from=$from)"

    companion object {
        fun of(
            from: String,
            email: OutgoingEmail,
        ) = ResendEmail(from, listOf(email.to.value), email.subject, email.html, email.text)
    }
}
