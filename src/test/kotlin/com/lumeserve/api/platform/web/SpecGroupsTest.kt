package com.lumeserve.api.platform.web

import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.shared.Module
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.media.Schema
import org.junit.jupiter.api.Test
import org.springdoc.core.models.GroupedOpenApi

class SpecGroupsTest {
    private val view = Permission(Module.IDENTITY, "me", "view")
    private val open = Permission(Module.IDENTITY, "sessions", "open")
    private val change = Permission(Module.ACCOUNT, "details", "change")
    private val invite = Permission(Module.ACCOUNT, "owners", "invite")

    private fun catalogue() =
        PermissionCatalogue(
            listOf(
                object : DeclaredPermissions {
                    override val roles = setOf(change)
                    override val anonymous = setOf(open)
                    override val person = setOf(view)
                    override val admin = setOf(invite)
                },
            ),
        )

    @Test
    fun `the public spec's Permission lists, sorted, what a person holds outside any account`() {
        // given
        val catalogue = catalogue()

        // when
        val permission = permissionIn(SpecGroups().publicSpec(catalogue))

        // then
        permission.extensions[SpecGroups.HELD_OUTSIDE_ACCOUNTS] shouldBe
            listOf("identity:me:view", "identity:sessions:open")
    }

    @Test
    fun `the admin spec's Permission lists nothing held outside any account`() {
        // given
        val catalogue = catalogue()

        // when
        val permission = permissionIn(SpecGroups().adminSpec(catalogue))

        // then
        permission.extensions.orEmpty() shouldNotContainKey SpecGroups.HELD_OUTSIDE_ACCOUNTS
    }

    private fun permissionIn(group: GroupedOpenApi): Schema<*> {
        val openApi = OpenAPI().components(Components())
        group.openApiCustomizers.forEach { it.customise(openApi) }
        return openApi.components.schemas.getValue("Permission")
    }
}
