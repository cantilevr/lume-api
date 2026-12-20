package com.lumeserve.api.identity.testing

import com.lumeserve.api.platform.security.DeclaredPermissions
import com.lumeserve.api.platform.testing.fixtures.module.TestPermissions
import org.springframework.boot.test.context.TestComponent

@TestComponent
class DeclaredTestPermissions : DeclaredPermissions {
    override val roles =
        setOf(TestPermissions.WIDGETS_ADD, TestPermissions.WIDGETS_READ, TestPermissions.WINES_ADD)
    override val anonymous = setOf(TestPermissions.WIDGETS_LOOK)
    override val person = setOf(TestPermissions.WIDGETS_COUNT_OUTSIDE)
    override val admin = setOf(TestPermissions.WIDGETS_COUNT_ALL)
    override val system = setOf(TestPermissions.WIDGETS_BREAK)
    override val agents = setOf(TestPermissions.WIDGETS_ADD, TestPermissions.WINES_ADD)
}
