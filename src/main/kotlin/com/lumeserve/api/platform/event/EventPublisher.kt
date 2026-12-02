package com.lumeserve.api.platform.event

interface EventPublisher {
    fun header(): EventHeader

    fun publish(event: Event)
}
