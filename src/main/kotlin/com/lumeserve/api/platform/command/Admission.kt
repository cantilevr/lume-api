package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.security.AnonymousActor
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.Permission
import com.lumeserve.api.platform.security.PermissionGate
import com.lumeserve.api.platform.security.ProductGate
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
        val actor = CurrentCall.get().actor
        val account = (input as? ForAccount)?.account
        if (!permissionGate.allows(actor, account, permission)) {
            if (actor == AnonymousActor) throw Unauthenticated(PlatformErrors.AUTH_REQUIRED)
            throw NotAllowed(PlatformErrors.ACCESS_DENIED)
        }
        if (permission.module.isProduct &&
            (account == null || !productGate.hasProduct(account, permission.module))
        ) {
            throw NotAllowed(PlatformErrors.PRODUCT_OFF)
        }
    }
}
