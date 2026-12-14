package com.lumeserve.api.cellar.internal.core.application.permission

import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.security.SessionId
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.shared.PersonId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.util.UUID

class CellarPermissionsTest {
    private val catalogue = PermissionCatalogue(listOf(CellarPermissions))

    @Test
    fun `every permission but the system's is a role's, so the OWNER's`() {
        // when
        val roles = catalogue.roles.map { it.key }.toSet()

        // then
        catalogue.declared shouldBe
            catalogue.roles + CellarPermissions.FILES_SWEEP +
            CellarPermissions.WINES_UNPUBLISH_UNNAMED
        roles shouldBe
            setOf(
                "cellar:wines:add",
                "cellar:wines:change",
                "cellar:wines:remove",
                "cellar:wines:publish",
                "cellar:wines:unpublish",
                "cellar:wines:list",
                "cellar:wines:view",
                "cellar:photos:upload",
                "cellar:photos:change",
                "cellar:photos:remove",
                "cellar:sheets:upload",
                "cellar:sheets:change",
                "cellar:sheets:remove",
            )
    }

    @Test
    fun `none is held outside an account, and the system holds only its own two`() {
        // given
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

        // when, then
        catalogue.heldOutsideAccounts.shouldBeEmpty()
        catalogue.own(person).shouldBeEmpty()
        catalogue.own(AnonymousActor).shouldBeEmpty()
        catalogue.own(AdminActor).shouldBeEmpty()
        catalogue.own(SystemActor).map { it.key } shouldBe
            listOf("cellar:files:sweep", "cellar:wines:unpublish-unnamed")
    }
}
