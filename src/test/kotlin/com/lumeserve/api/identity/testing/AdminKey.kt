package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.internal.adapter.security.ApiKeyFilter
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

object AdminKey {
    const val HEADER = ApiKeyFilter.HEADER
    const val VALUE = "lume-test-admin-key"
    const val HASH = "3cfd82b572d4a0782a4cd5ddca2cd035107762a3859fdf82e66125e14a01f628"
}

@RestController
@TestComponent
class AdminCallController {
    @GetMapping(PATH)
    fun call(): CallSeen = CallSeen.of(CurrentCall.get())

    companion object {
        const val PATH = "/admin/fixture/call"
    }
}
