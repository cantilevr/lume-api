package com.lumeserve.api.notification.internal.adapter

import com.lumeserve.api.notification.internal.core.application.service.SignInPage
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmailSettings::class, SignInPage::class)
class EmailConfig
