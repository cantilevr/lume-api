package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.Module
import com.lumeserve.api.shared.PersonId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.util.UUID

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
        @EnumSource(Holder::class)
        fun `refuses a role permission that a person, admin or system holds`(holder: Holder) {
            // given
            val both = holder.declaring(wines)

            // when
            val refused = shouldThrow<IllegalStateException> { PermissionCatalogue(listOf(both)) }

            // then
            refused.message shouldContain "cellar:wines:add"
        }
    }

    @Nested
    inner class Declared {
        @Test
        fun `holds every permission any module declares, whoever holds it`() {
            // given
            val cellar = declared(roles = setOf(wines), anonymous = setOf(look))
            val account = declared(person = setOf(mine), admin = setOf(list), system = setOf(sweep))

            // when
            val catalogue = PermissionCatalogue(listOf(cellar, account))

            // then
            catalogue.declared shouldContainExactlyInAnyOrder setOf(wines, look, mine, list, sweep)
        }
    }

    @Nested
    inner class HeldOutsideAccounts {
        @Test
        fun `holds a person's own permissions and anyone's, from every module`() {
            // given
            val account =
                declared(roles = setOf(wines), anonymous = setOf(look), admin = setOf(list))
            val identity = declared(person = setOf(mine), system = setOf(sweep))

            // when
            val catalogue = PermissionCatalogue(listOf(account, identity))

            // then
            catalogue.heldOutsideAccounts shouldContainExactlyInAnyOrder setOf(mine, look)
        }
    }

    @Nested
    inner class Own {
        @Test
        fun `answers each actor's own permissions, from every module`() {
            // given
            val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))
            val account =
                declared(anonymous = setOf(look), person = setOf(mine), admin = setOf(list))
            val identity = declared(system = setOf(sweep))
            val catalogue = PermissionCatalogue(listOf(account, identity))

            // when
            val own =
                listOf(
                    AnonymousActor,
                    person,
                    AdminActor,
                    SystemActor,
                ).associateWith(catalogue::own)

            // then
            own shouldBe
                mapOf(
                    AnonymousActor to setOf(look),
                    person to setOf(mine, look),
                    AdminActor to setOf(list),
                    SystemActor to setOf(sweep),
                )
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

    enum class Holder(
        val declaring: (Permission) -> DeclaredPermissions,
    ) {
        PERSON({ declared(roles = setOf(it), person = setOf(it)) }),
        ADMIN({ declared(roles = setOf(it), admin = setOf(it)) }),
        SYSTEM({ declared(roles = setOf(it), system = setOf(it)) }),
    }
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
