package com.lumeserve.api.identity.internal.core.application.permission

import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.util.UUID

class IdentityPermissionsTest {
    private val catalogue = PermissionCatalogue(listOf(IdentityPermissions))

    @Test
    fun `declares every permission in application md, held as the README says`() {
        // given
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

        // when
        val anonymous = catalogue.own(AnonymousActor).keys()
        val ownedByPerson = catalogue.own(person).keys()
        val system = catalogue.own(SystemActor).keys()
        val admin = catalogue.own(AdminActor)
        val roles = catalogue.roles

        // then
        anonymous shouldBe
            setOf(
                "identity:sign-in-links:request",
                "identity:sessions:open",
                "identity:oauth-clients:register",
                "identity:authorizations:start",
                "identity:oauth-tokens:issue",
                "identity:oauth-tokens:revoke",
            )
        ownedByPerson shouldBe
            anonymous +
            setOf(
                "identity:sessions:end",
                "identity:me:view",
                "identity:me:change-language",
                "identity:authorizations:view",
                "identity:authorizations:deny",
            )
        system shouldBe
            setOf(
                "identity:links:delete-dead",
                "identity:sessions:delete-ended",
                "identity:oauth-data:delete-dead",
                "identity:connections:delete-ended",
            )
        admin.shouldBeEmpty()
        roles.keys() shouldBe
            setOf(
                "identity:agents:connect",
                "identity:agents:list",
                "identity:agents:disconnect",
            )
        catalogue.openToAgents.shouldBeEmpty()
    }

    private fun Set<Permission>.keys() = map { it.key }.toSet()
}
