package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.Actor
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionGate
import com.lumeserve.api.platform.security.ProductGate
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component

@Component
class Admission(
    private val permissionGate: PermissionGate,
    private val productGate: ProductGate,
) {
    fun admit(
        permission: Permission,
        input: Any,
    ) {
        val call = CurrentCall.get()
        val actor = call.actor
        val account = (input as? ForAccount)?.account
        if (!permissionGate.allows(actor, account, permission)) throw denied(actor)
        if (permission.module.isProduct && call.job == null && !hasProduct(account, permission)) {
            throw NotAllowed(PlatformErrors.PRODUCT_OFF)
        }
    }

    private fun hasProduct(
        account: AccountId?,
        permission: Permission,
    ): Boolean = account != null && productGate.hasProduct(account, permission.module)

    private fun denied(actor: Actor): Refusal =
        if (actor == AnonymousActor) {
            Unauthenticated(PlatformErrors.AUTH_REQUIRED)
        } else {
            NotAllowed(PlatformErrors.ACCESS_DENIED)
        }
}
