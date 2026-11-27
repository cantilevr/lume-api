package com.lumeserve.api.platform.web

@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class Refuses(
    vararg val codes: String,
)
