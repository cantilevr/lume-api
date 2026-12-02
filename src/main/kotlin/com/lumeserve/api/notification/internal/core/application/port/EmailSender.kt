package com.lumeserve.api.notification.internal.core.application.port

import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail

interface EmailSender {
    fun send(email: OutgoingEmail)
}
