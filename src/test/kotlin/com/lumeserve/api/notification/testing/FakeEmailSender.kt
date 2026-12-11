package com.lumeserve.api.notification.testing

import com.lumeserve.api.notification.internal.core.application.port.EmailSender
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.shared.Email
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.test.context.TestComponent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@TestComponent
@ConditionalOnProperty(prefix = "lume.email", name = ["sender"], havingValue = "fake")
class FakeEmailSender : EmailSender {
    private val all = CopyOnWriteArrayList<OutgoingEmail>()
    private val failing = ConcurrentHashMap.newKeySet<Email>()

    val sent: List<OutgoingEmail> get() = all.toList()

    override fun send(email: OutgoingEmail) {
        check(!failing.remove(email.to)) { "The fake email sender fails" }
        all += email
    }

    fun sentTo(email: Email): List<OutgoingEmail> = all.filter { it.to == email }

    fun failNextTo(email: Email) {
        failing += email
    }
}
