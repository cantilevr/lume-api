package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.security.CurrentCall
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@TestComponent
class CallController {
    @GetMapping("/fixture/call")
    fun call(): CallSeen = CallSeen.of(CurrentCall.get())
}

data class CallSeen(
    val actor: String,
    val commandId: String?,
    val occurredAt: String,
    val job: String?,
) {
    companion object {
        fun of(call: CurrentCall) =
            CallSeen(
                call.actor.toString(),
                call.commandId?.value?.toString(),
                call.occurredAt.toString(),
                call.job,
            )
    }
}
