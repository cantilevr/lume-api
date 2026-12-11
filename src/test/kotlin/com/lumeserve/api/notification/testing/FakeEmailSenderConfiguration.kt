package com.lumeserve.api.notification.testing

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.context.annotation.Import

@AutoConfiguration
@Import(FakeEmailSender::class)
class FakeEmailSenderConfiguration
