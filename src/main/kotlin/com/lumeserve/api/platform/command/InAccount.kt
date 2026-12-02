package com.lumeserve.api.platform.command

@Target(AnnotationTarget.VALUE_PARAMETER)
annotation class InAccount

@Target(AnnotationTarget.FUNCTION)
annotation class OutsideAccount

@Target(AnnotationTarget.FUNCTION)
annotation class EveryAccount
