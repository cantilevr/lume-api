package com.lumeserve.api.account.testing

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(AccountBuilder::class, AccountRows::class)
class AccountFixtures
