package com.lumeserve.api.platform.persistence

import org.springframework.boot.sql.init.dependency.AbstractBeansOfTypeDatabaseInitializerDetector

class MigrationsDetector : AbstractBeansOfTypeDatabaseInitializerDetector() {
    override fun getDatabaseInitializerBeanTypes(): Set<Class<*>> = setOf(Migrations::class.java)
}
