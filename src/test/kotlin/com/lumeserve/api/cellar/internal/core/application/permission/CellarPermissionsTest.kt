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
    fun `every permission but the system's and the anonymous' is a role's, so the OWNER's`() {
        // when
        val roles = catalogue.roles.map { it.key }.toSet()

        // then
        catalogue.declared shouldBe
            catalogue.roles + CellarPermissions.FILES_SWEEP +
            CellarPermissions.WINES_UNPUBLISH_UNNAMED + CellarPermissions.SELLERS_LIST +
            CellarPermissions.SELLERS_VIEW +
            CellarPermissions.CATALOGUE_LIST + CellarPermissions.CATALOGUE_VIEW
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
    fun `agents may keep the wines, and nothing else, never their photos or sheets`() {
        // when
        val agents = catalogue.openToAgents.map { it.key }.toSet()

        // then
        agents shouldBe
            setOf(
                "cellar:wines:list",
                "cellar:wines:view",
                "cellar:wines:add",
                "cellar:wines:change",
                "cellar:wines:publish",
                "cellar:wines:unpublish",
                "cellar:wines:remove",
            )
    }

    @Test
    fun `the public permissions are held outside an account, by all, the system its own two`() {
        // given
        val person = PersonActor(PersonId(UUID.randomUUID()), SessionId(UUID.randomUUID()))

        // when, then
        val public =
            listOf(
                "cellar:sellers:list",
                "cellar:sellers:view",
                "cellar:catalogue:list",
                "cellar:catalogue:view",
            )
        catalogue.heldOutsideAccounts.map { it.key } shouldBe public
        catalogue.own(person).map { it.key } shouldBe public
        catalogue.own(AnonymousActor).map { it.key } shouldBe public
        catalogue.own(AdminActor).shouldBeEmpty()
        catalogue.own(SystemActor).map { it.key } shouldBe
            listOf("cellar:files:sweep", "cellar:wines:unpublish-unnamed")
    }
}
