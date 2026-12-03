package com.lumeserve.api.notification.internal.adapter.smtp

import com.lumeserve.api.notification.internal.core.application.port.EmailSender
import com.lumeserve.api.notification.internal.core.domain.OutgoingEmail
import com.lumeserve.api.platform.observability.OutsideCall
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.observability.OutsideCalls.Outcome
import jakarta.mail.internet.MimeMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.MimeMessageHelper
import java.time.Duration

class SmtpEmailSender(
    private val mail: JavaMailSender,
    private val from: String,
    private val outsideCalls: OutsideCalls,
) : EmailSender {
    override fun send(email: OutgoingEmail) {
        val started = System.nanoTime()
        val result = runCatching { mail.send(messageOf(email)) }
        outsideCalls.record(
            OutsideCall(
                SERVICE,
                OPERATION,
                if (result.isSuccess) Outcome.DONE else Outcome.FAILED,
                null,
                Duration.ofNanos(System.nanoTime() - started),
            ),
        )
        result.getOrThrow()
    }

    private fun messageOf(email: OutgoingEmail): MimeMessage =
        mail.createMimeMessage().also { message ->
            MimeMessageHelper(message, true, Charsets.UTF_8.name()).apply {
                setFrom(from)
                setTo(email.to.value)
                setSubject(email.subject)
                setText(email.text, email.html)
            }
        }

    private companion object {
        const val SERVICE = "smtp"
        const val OPERATION = "send_email"
    }
}
