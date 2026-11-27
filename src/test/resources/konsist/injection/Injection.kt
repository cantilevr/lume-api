package com.lumeserve.api.account.internal.core.application.service

import jakarta.inject.Inject
import org.springframework.beans.factory.annotation.Autowired

class AccountStore(private val repository: AccountRepository) {
    @Autowired
    lateinit var clock: Clock

    @Inject
    lateinit var events: EventPublisher

    val name: String = "store"
}
