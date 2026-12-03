package com.lumeserve.api.notification.internal.adapter.smtp

import com.lumeserve.api.notification.internal.adapter.EmailSettings
import com.lumeserve.api.platform.observability.OutsideCalls
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.mail.javamail.JavaMailSender

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "lume.email", name = ["sender"], havingValue = "smtp")
class SmtpConfig {
    @Bean
    fun smtpEmailSender(
        mail: JavaMailSender,
        settings: EmailSettings,
        outsideCalls: OutsideCalls,
    ): SmtpEmailSender = SmtpEmailSender(mail, settings.from, outsideCalls)
}
