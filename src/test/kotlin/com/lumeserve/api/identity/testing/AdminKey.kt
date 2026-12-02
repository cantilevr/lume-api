package com.lumeserve.api.identity.testing

import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

object AdminKey {
    const val HEADER = "X-Api-Key"
    const val VALUE = "lume-test-admin-key"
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
