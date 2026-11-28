package com.lumeserve.api.platform.web

import kotlin.reflect.KClass

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Sends(
    val input: KClass<*>,
)
