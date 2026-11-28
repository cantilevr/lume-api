package com.lumeserve.api.platform.testing.fixtures.module

import com.lumeserve.api.platform.persistence.Migrations
import com.lumeserve.api.platform.persistence.Schema
import org.springframework.beans.factory.InitializingBean
import org.springframework.boot.test.context.TestComponent

@TestComponent
class TestModuleMigration(
    private val migrations: Migrations,
) : InitializingBean {
    override fun afterPropertiesSet() {
        migrations.migrate(schema)
    }

    private companion object {
        val schema =
            Schema("test_module", "com/lumeserve/api/platform/testing/fixtures/module/migration")
    }
}
