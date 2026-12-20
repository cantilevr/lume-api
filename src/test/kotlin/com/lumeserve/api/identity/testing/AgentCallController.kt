package com.lumeserve.api.identity.testing

import com.lumeserve.api.platform.security.AgentCalls
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.testing.fixtures.CallSeen
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@TestComponent
class AgentCallController {
    @PostMapping(AgentCalls.MCP)
    fun mcp(): CallSeen = CallSeen.of(CurrentCall.get())

    @GetMapping(OAUTH, WELL_KNOWN)
    fun call(): CallSeen = CallSeen.of(CurrentCall.get())

    companion object {
        const val OAUTH = "/oauth/fixture/call"
        const val WELL_KNOWN = "/.well-known/fixture/call"
    }
}
