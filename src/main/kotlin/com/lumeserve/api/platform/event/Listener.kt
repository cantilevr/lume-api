package com.lumeserve.api.platform.event

import org.springframework.core.annotation.AliasFor
import org.springframework.scheduling.annotation.Async
import org.springframework.transaction.event.TransactionalEventListener

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
@MustBeDocumented
@Async(EventsConfig.LISTENERS)
@TransactionalEventListener
annotation class Listener(
    @get:AliasFor(annotation = TransactionalEventListener::class, attribute = "id")
    val name: String,
)
