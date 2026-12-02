package com.lumeserve.api.platform.event

import org.springframework.beans.factory.ListableBeanFactory
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.util.ClassUtils
import org.springframework.util.ReflectionUtils

object Listeners {
    fun namesIn(beans: ListableBeanFactory): List<String> =
        beans.beanDefinitionNames
            .mapNotNull { beans.getType(it, false) }
            .flatMap {
                ReflectionUtils
                    .getUniqueDeclaredMethods(
                        ClassUtils.getUserClass(it),
                    ).asList()
            }.mapNotNull {
                AnnotatedElementUtils
                    .findMergedAnnotation(
                        it,
                        Listener::class.java,
                    )?.name
            }
}
