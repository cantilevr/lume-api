package com.lumeserve.api.listing.internal.core.application.permission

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

class ListingPermissionsTest {
    private val catalogue = PermissionCatalogue(listOf(ListingPermissions))

    @Test
    fun `declares every permission in application md, held as the README says`() {
        // given
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

        // when
        val system = catalogue.own(SystemActor).keys()

        // then
        system shouldBe setOf("listing:photos:sweep")
        catalogue.own(AdminActor).shouldBeEmpty()
        catalogue.own(person).shouldBeEmpty()
        catalogue.own(AnonymousActor).shouldBeEmpty()
        catalogue.roles.shouldBeEmpty()
    }

    private fun Set<Permission>.keys() = map { it.key }.toSet()
}
