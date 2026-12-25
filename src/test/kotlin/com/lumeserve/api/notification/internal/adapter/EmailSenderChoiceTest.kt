package com.lumeserve.api.notification.internal.adapter

import com.lumeserve.api.notification.internal.adapter.resend.ResendConfig
import com.lumeserve.api.notification.internal.adapter.resend.ResendEmailSender
import com.lumeserve.api.notification.internal.adapter.smtp.SmtpConfig
import com.lumeserve.api.notification.internal.adapter.smtp.SmtpEmailSender
import com.lumeserve.api.notification.internal.core.application.port.EmailSender
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.testing.IntegrationTest
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import io.micrometer.observation.ObservationRegistry
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.NoSuchBeanDefinitionException
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.NestedExceptionUtils
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.JavaMailSenderImpl

@IntegrationTest
class EmailSenderChoiceTest {
    private val app =
        ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration::class.java))
            .withUserConfiguration(
                EmailConfig::class.java,
                ResendConfig::class.java,
                SmtpConfig::class.java,
            ).withBean(OutsideCalls::class.java, { OutsideCalls(SimpleMeterRegistry()) })
            .withBean(ObservationRegistry::class.java, { ObservationRegistry.NOOP })
            .withInitializer(ConfigDataApplicationContextInitializer())
            .withPropertyValues(
                "lume.email.from=lume <no-reply@lumeserve.com>",
                "lume.web.sign-in-url=https://console.lumeserve.test/sign-in",
            )

    @Test
    fun `with the smtp sender, emails go to the SMTP server in spring's mail settings`() {
        // given
        val smtp =
            app.withPropertyValues(
                "lume.email.sender=smtp",
                "spring.mail.host=mailpit.test",
                "spring.mail.port=1025",
            )

        // when
        smtp.run { context ->
            // then
            context.getBean(EmailSender::class.java).shouldBeInstanceOf<SmtpEmailSender>()
            val mail = context.getBean(JavaMailSenderImpl::class.java)
            mail.host shouldBe "mailpit.test"
            mail.port shouldBe 1025
            mail.javaMailProperties shouldBe
                mapOf(
                    "mail.smtp.connectiontimeout" to "5000",
                    "mail.smtp.timeout" to "10000",
                    "mail.smtp.writetimeout" to "10000",
                )
        }
    }

    @Test
    fun `with the resend sender, emails go through Resend`() {
        // given
        val resend =
            app.withPropertyValues(
                "lume.email.sender=resend",
                "lume.email.resend-api-key=re_test_key",
            )

        // when
        resend.run { context ->
            // then
            context.getBean(EmailSender::class.java).shouldBeInstanceOf<ResendEmailSender>()
        }
    }

    @Test
    fun `the API doesn't start with the smtp sender and no SMTP server`() {
        // given
        val smtp = app.withPropertyValues("lume.email.sender=smtp")

        // when
        smtp.run { context ->
            // then
            val missing =
                NestedExceptionUtils.getMostSpecificCause(
                    context.startupFailure.shouldNotBeNull(),
                )
            missing.shouldBeInstanceOf<NoSuchBeanDefinitionException>()
            missing.beanType shouldBe JavaMailSender::class.java
        }
    }
}
