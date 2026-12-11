package com.lumeserve.api.identity.internal.adapter.web

import com.lumeserve.api.identity.PersonName
import com.lumeserve.api.platform.testing.TextValueType
import org.junit.jupiter.api.Test

class IdentityValueSchemasTest {
    @Test
    fun `a person's name refuses with the codes its schema's rules name`() {
        // given
        val name = TextValueType(IdentityValueSchemas().personNameSchema(), PersonName::of)

        // when, then
        name.refusesWithItsSchemasCodes()
    }
}
