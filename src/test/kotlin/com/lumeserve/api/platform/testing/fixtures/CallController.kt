package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.command.Dispatcher
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.testing.fixtures.module.TestCommand
import com.lumeserve.api.platform.web.Sends
import com.lumeserve.api.shared.AccountId
import org.springframework.boot.test.context.TestComponent
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@TestComponent
class CallController(
    private val dispatcher: Dispatcher,
) {
    @GetMapping("/fixture/call")
    fun call(): CallSeen = CallSeen.of(CurrentCall.get())

    @PostMapping("/fixture/accounts/{accountId}/widgets")
    @Sends(TestCommand::class)
    fun addWidget(
        @PathVariable accountId: UUID,
    ): CallSeen = CallSeen.of(dispatcher.send(TestCommand(AccountId(accountId))))
}

data class CallSeen(
    val actor: String,
    val commandId: String?,
    val occurredAt: String,
) {
    companion object {
        fun of(call: CurrentCall) =
            CallSeen(
                call.actor.toString(),
                call.commandId?.value?.toString(),
                call.occurredAt.toString(),
            )
    }
}
