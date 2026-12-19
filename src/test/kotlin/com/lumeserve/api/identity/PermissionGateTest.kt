package com.lumeserve.api.identity

import com.lumeserve.api.identity.testing.DeclaredTestPermissions
import com.lumeserve.api.identity.testing.IdentityFixtures
import com.lumeserve.api.identity.testing.PersonBuilder
import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AdminActor
import com.lumeserve.api.platform.security.AgentActor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.ConnectionId
import com.lumeserve.api.platform.security.OAuthClientId
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionCatalogue
import com.lumeserve.api.platform.security.PermissionGate
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.platform.testing.UseCaseTest
import com.lumeserve.api.platform.testing.fixtures.attempt
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import com.lumeserve.api.platform.testing.fixtures.refusalCode
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.time.Clock
import java.util.UUID

@Import(IdentityFixtures::class, DeclaredTestPermissions::class)
class PermissionGateTest(
    dispatcher: Dispatcher,
    clock: Clock,
    private val gate: PermissionGate,
    private val catalogue: PermissionCatalogue,
    private val builder: PersonBuilder,
) : UseCaseTest(dispatcher, clock) {
    private val roles =
        setOf(TestPermissions.WIDGETS_ADD, TestPermissions.WIDGETS_READ, TestPermissions.WINES_ADD)
    private val adminAndSystem =
        setOf(TestPermissions.WIDGETS_COUNT_ALL, TestPermissions.WIDGETS_BREAK)

    @Nested
    inner class ThroughTheDispatcher {
        @Test
        fun `is identity's, and lets an owner's command through`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)

            // when
            val call = send(TestCommand(account), by = owner.actor)

            // then
            gate.shouldBeInstanceOf<IdentityApi>()
            call.actor shouldBe owner.actor
        }

        @Test
        fun `refuses a person's command in an account they're not a member of`() {
            // given
            val stranger = builder.aPerson()

            // when
            val refused = attempt { send(TestCommand(anAccount()), by = stranger.actor) }

            // then
            refusalCode(refused) shouldBe "access.denied"
        }
    }

    @Nested
    inner class Allows {
        @Test
        fun `allows each actor their own permissions, in an account or outside one`() {
            // given
            val person = builder.aPerson().actor
            val own =
                mapOf<Actor, Permission>(
                    AnonymousActor to TestPermissions.WIDGETS_LOOK,
                    person to TestPermissions.WIDGETS_COUNT_OUTSIDE,
                    AdminActor to TestPermissions.WIDGETS_COUNT_ALL,
                    SystemActor to TestPermissions.WIDGETS_BREAK,
                )

            // when
            val outside = own.map { (actor, permission) -> gate.allows(actor, null, permission) }
            val inAccount =
                own.map { (actor, permission) ->
                    gate.allows(actor, anAccount(), permission)
                }

            // then
            outside shouldBe listOf(true, true, true, true)
            inAccount shouldBe listOf(true, true, true, true)
        }

        @Test
        fun `allows a person what anonymous callers may do, member or not`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)
            val stranger = builder.aPerson()

            // when
            val asOwner = gate.allows(owner.actor, account, TestPermissions.WIDGETS_LOOK)
            val asStranger = gate.allows(stranger.actor, account, TestPermissions.WIDGETS_LOOK)
            val outside = gate.allows(stranger.actor, null, TestPermissions.WIDGETS_LOOK)

            // then
            listOf(asOwner, asStranger, outside) shouldBe listOf(true, true, true)
        }

        @Test
        fun `refuses each actor the others' own permissions`() {
            // given
            val person = builder.aPerson().actor

            // when
            val anonymous = gate.allows(AnonymousActor, null, TestPermissions.WIDGETS_COUNT_OUTSIDE)
            val asPerson = gate.allows(person, null, TestPermissions.WIDGETS_COUNT_ALL)
            val admin = gate.allows(AdminActor, null, TestPermissions.WIDGETS_BREAK)
            val system = gate.allows(SystemActor, null, TestPermissions.WIDGETS_LOOK)

            // then
            listOf(anonymous, asPerson, admin, system) shouldBe listOf(false, false, false, false)
        }

        @Test
        fun `allows an owner every role permission in their account`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)

            // when
            val allowed = roles.filter { gate.allows(owner.actor, account, it) }

            // then
            allowed shouldContainExactlyInAnyOrder roles
        }

        @Test
        fun `refuses an owner their role's permissions in another account, or outside any`() {
            // given
            val owner = builder.anOwner(anAccount())

            // when
            val elsewhere = roles.filter { gate.allows(owner.actor, anAccount(), it) }
            val outside = roles.filter { gate.allows(owner.actor, null, it) }

            // then
            elsewhere.shouldBeEmpty()
            outside.shouldBeEmpty()
        }

        @Test
        fun `never allows an owner an admin or system permission`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)

            // when
            val allowed = adminAndSystem.filter { gate.allows(owner.actor, account, it) }

            // then
            allowed.shouldBeEmpty()
        }

        @Test
        fun `never allows a permission no module declares`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)
            val undeclared = TestPermissions.WIDGETS_COUNT

            // when
            val allowed = gate.allows(owner.actor, account, undeclared)

            // then
            allowed shouldBe false
        }

        @Test
        fun `refuses an agent everything, even its owner's role permissions in its account`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)
            val agent =
                AgentActor(
                    owner.actor.person,
                    account,
                    ConnectionId(UUID.randomUUID()),
                    OAuthClientId(UUID.randomUUID()),
                )

            // when
            val allowed = catalogue.declared.filter { gate.allows(agent, account, it) }
            val granted = gate.granted(agent, account)

            // then
            allowed.shouldBeEmpty()
            granted.shouldBeEmpty()
        }

        @Test
        fun `refuses the other actors the role permissions`() {
            // given
            val account = anAccount()
            val others = listOf(AnonymousActor, AdminActor, SystemActor)

            // when
            val allowed =
                others.flatMap { actor ->
                    roles.filter { gate.allows(actor, account, it) }
                }

            // then
            allowed.shouldBeEmpty()
        }

        @Test
        fun `sees a membership added after a refusal on the next check`() {
            // given
            val account = anAccount()
            val person = builder.aPerson()
            val before = gate.allows(person.actor, account, TestPermissions.WIDGETS_ADD)

            // when
            builder.makeOwner(account, person)
            val after = gate.allows(person.actor, account, TestPermissions.WIDGETS_ADD)

            // then
            before shouldBe false
            after shouldBe true
        }

        @Test
        fun `sees a membership removed after an allowed check on the next check`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)
            val before = gate.allows(owner.actor, account, TestPermissions.WIDGETS_ADD)

            // when
            builder.removeMembership(account, owner)
            val after = gate.allows(owner.actor, account, TestPermissions.WIDGETS_ADD)

            // then
            before shouldBe true
            after shouldBe false
        }
    }

    @Nested
    inner class Granted {
        @Test
        fun `lists every role permission for an owner, and nothing else`() {
            // given
            val account = anAccount()
            val owner = builder.anOwner(account)

            // when
            val granted = gate.granted(owner.actor, account)

            // then
            granted shouldBe catalogue.roles
            granted shouldContainAll roles
            granted shouldNotContainAnyOf
                adminAndSystem + TestPermissions.WIDGETS_LOOK +
                TestPermissions.WIDGETS_COUNT_OUTSIDE
        }

        @Test
        fun `lists nothing for a person in an account they're not a member of`() {
            // given
            val owner = builder.anOwner(anAccount())

            // when
            val granted = gate.granted(owner.actor, anAccount())

            // then
            granted.shouldBeEmpty()
        }

        @Test
        fun `lists nothing for the other actors`() {
            // given
            val account = anAccount()

            // when
            val granted =
                listOf(
                    AnonymousActor,
                    AdminActor,
                    SystemActor,
                ).flatMap { gate.granted(it, account) }

            // then
            granted.shouldBeEmpty()
        }
    }

    private fun anAccount() = AccountId(UUID.randomUUID())
}
