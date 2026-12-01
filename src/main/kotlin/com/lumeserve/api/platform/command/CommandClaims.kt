package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.Malformed
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.SystemActor
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

@Component
class CommandClaims(
    private val log: CommandLog,
    private val json: CommandJson,
    private val clock: Clock,
) {
    @Suppress("ThrowsCount")
    fun <R> run(
        route: Route,
        command: Command<R>,
        account: AccountId,
        work: (RunningCommand) -> R,
    ): R {
        val entry = LogEntry.of(commandId(), route.name, clock)
        return when (val claim = log.claim(account, entry, json.hash(route.name, command))) {
            is Claim.New -> {
                runAndFinish(account, RunningCommand(entry, claim.run), work)
            }

            Claim.Running -> {
                throw Conflict(PlatformErrors.COMMAND_IN_PROGRESS, retryAfter = RETRY)
            }

            Claim.Written -> {
                throw Conflict(PlatformErrors.COMMAND_ALREADY_DONE)
            }

            Claim.Reused -> {
                throw Refused(PlatformErrors.COMMAND_ID_REUSED)
            }

            is Claim.Done -> {
                @Suppress("UNCHECKED_CAST")
                json.replay(claim.answer, route.resultType) as R
            }
        }
    }

    private fun <R> runAndFinish(
        account: AccountId,
        running: RunningCommand,
        work: (RunningCommand) -> R,
    ): R {
        val run = checkNotNull(running.run)
        val result =
            try {
                work(running)
            } catch (busy: TryLater) {
                throw busy
            } catch (refusal: Refusal) {
                log.finish(account, running.id, run, json.refusal(refusal))
                throw refusal
            }
        log.finish(account, running.id, run, json.result(result))
        return result
    }

    private fun commandId(): CommandId {
        val call = CurrentCall.get()
        return call.commandId
            ?: if (call.actor == SystemActor) {
                CommandId.new(clock)
            } else {
                throw Malformed(PlatformErrors.IDEMPOTENCY_KEY_MISSING)
            }
    }

    private companion object {
        val RETRY: Duration = Duration.ofSeconds(1)
    }
}
