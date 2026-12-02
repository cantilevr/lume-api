package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.Module
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

class PermissionCatalogueTest {
    private val wines = Permission(Module.CELLAR, "wines", "add")
    private val menu = Permission(Module.MENU, "dishes", "add")
    private val look = Permission(Module.ACCOUNT, "widgets", "look")
    private val mine = Permission(Module.ACCOUNT, "accounts", "list-mine")
    private val list = Permission(Module.ACCOUNT, "accounts", "list")
    private val sweep = Permission(Module.IDENTITY, "links", "delete-dead")

    @Nested
    inner class Roles {
        @Test
        fun `holds every module's role permissions`() {
            // given
            val cellar = declared(roles = setOf(wines))
            val kitchen = declared(roles = setOf(menu), admin = setOf(list))

            // when
            val catalogue = PermissionCatalogue(listOf(cellar, kitchen))

            // then
            catalogue.roles shouldContainExactlyInAnyOrder setOf(wines, menu)
        }

        @Test
        fun `is empty when no module declares any`() {
            // when
            val catalogue = PermissionCatalogue(emptyList())

            // then
            catalogue.roles.shouldBeEmpty()
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("com.lumeserve.api.platform.security.PermissionCatalogueTest#heldByAnActor")
        fun `refuses a role permission that an actor holds`(holder: String) {
            // given
            val both = declaredHeldBy(holder, wines)

            // when
            val refused = shouldThrow<IllegalStateException> { PermissionCatalogue(listOf(both)) }

            // then
            refused.message shouldContain "cellar:wines:add"
        }
    }

    @Nested
    inner class Own {
        @Test
        fun `answers each actor's own permissions, from every module`() {
            // given
            val account =
                declared(anonymous = setOf(look), person = setOf(mine), admin = setOf(list))
            val identity = declared(system = setOf(sweep))
            val catalogue = PermissionCatalogue(listOf(account, identity))

            // when
            val own = Actors.all().associateWith { catalogue.own(it) }

            // then
            own.values.toList() shouldBe listOf(setOf(look), setOf(mine), setOf(list), setOf(sweep))
        }

        @Test
        fun `never includes a role permission`() {
            // given
            val catalogue = PermissionCatalogue(listOf(declared(roles = setOf(wines))))

            // when
            val own = Actors.all().flatMap { catalogue.own(it) }

            // then
            own.shouldBeEmpty()
        }
    }

    private fun declaredHeldBy(
        holder: String,
        permission: Permission,
    ): DeclaredPermissions =
        when (holder) {
            "person" -> declared(roles = setOf(permission), person = setOf(permission))
            "admin" -> declared(roles = setOf(permission), admin = setOf(permission))
            else -> declared(roles = setOf(permission), system = setOf(permission))
        }

    private fun declared(
        roles: Set<Permission> = emptySet(),
        anonymous: Set<Permission> = emptySet(),
        person: Set<Permission> = emptySet(),
        admin: Set<Permission> = emptySet(),
        system: Set<Permission> = emptySet(),
    ): DeclaredPermissions =
        object : DeclaredPermissions {
            override val roles = roles
            override val anonymous = anonymous
            override val person = person
            override val admin = admin
            override val system = system
        }

    companion object {
        @JvmStatic
        fun heldByAnActor() = listOf("person", "admin", "system")
    }
}
