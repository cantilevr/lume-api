package com.lumeserve.api.platform.command

import com.lumeserve.api.platform.error.Conflict
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.Malformed
import com.lumeserve.api.platform.error.NotAllowed
import com.lumeserve.api.platform.error.NotFound
import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.platform.error.Refused
import com.lumeserve.api.platform.error.TryLater
import com.lumeserve.api.platform.error.Unauthenticated
import com.lumeserve.api.platform.error.Unavailable
import org.springframework.core.ResolvableType
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.MapperFeature
import tools.jackson.databind.SerializationFeature
import tools.jackson.databind.json.JsonMapper
import java.security.MessageDigest

@Component
class CommandJson(
    private val json: JsonMapper,
) {
    private val sorted: JsonMapper =
        json
            .rebuild()
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build()

    fun hash(
        name: String,
        command: Any,
    ): ByteArray =
        MessageDigest
            .getInstance("SHA-256")
            .digest("$name\n${sorted.writeValueAsString(command)}".toByteArray())

    fun result(result: Any?): String =
        json.writeValueAsString(mapOf(RESULT to if (result == Unit) null else result))

    fun refusal(refusal: Refusal): String {
        require(refusal !is TryLater && refusal !is Unavailable) { "$refusal is never stored" }
        return json.writeValueAsString(mapOf(REFUSAL to StoredRefusal.of(refusal)))
    }

    fun replay(
        answer: String,
        type: ResolvableType,
    ): Any? {
        val stored = json.readTree(answer)
        stored.get(REFUSAL)?.let { throw json.treeToValue(it, StoredRefusal::class.java).refusal() }
        if (type.resolve() == Unit::class.java) return Unit
        return try {
            json.treeToValue<Any?>(stored.get(RESULT), json.typeFactory.constructType(type.type))
        } catch (_: JacksonException) {
            throw Conflict(PlatformErrors.COMMAND_ALREADY_DONE)
        }
    }

    data class StoredRefusal(
        val kind: String,
        val code: String,
        val params: Map<String, Any?> = emptyMap(),
        val errors: List<StoredFieldError> = emptyList(),
    ) {
        fun refusal(): Refusal =
            when (kind) {
                "refused" -> {
                    Refused(code, params)
                }

                "invalid" -> {
                    Invalid(
                        errors.map { FieldError(it.field, ErrorCode(it.code), it.params) },
                    )
                }

                "malformed" -> {
                    Malformed(code, params)
                }

                "unauthenticated" -> {
                    Unauthenticated(code, params)
                }

                "not_found" -> {
                    NotFound(code, params)
                }

                "not_allowed" -> {
                    NotAllowed(code, params)
                }

                "conflict" -> {
                    Conflict(code, params)
                }

                else -> {
                    error("a stored refusal of an unknown kind, $kind")
                }
            }

        companion object {
            fun of(refusal: Refusal): StoredRefusal {
                val code = refusal.code.key
                return when (refusal) {
                    is Refused -> {
                        StoredRefusal("refused", code, refusal.params)
                    }

                    is Invalid -> {
                        StoredRefusal(
                            "invalid",
                            code,
                            errors =
                                refusal.errors.map {
                                    StoredFieldError(
                                        it.field,
                                        it.code.key,
                                        it.params,
                                    )
                                },
                        )
                    }

                    is Malformed -> {
                        StoredRefusal("malformed", code, refusal.params)
                    }

                    is Unauthenticated -> {
                        StoredRefusal("unauthenticated", code, refusal.params)
                    }

                    is NotFound -> {
                        StoredRefusal("not_found", code, refusal.params)
                    }

                    is NotAllowed -> {
                        StoredRefusal("not_allowed", code, refusal.params)
                    }

                    is Conflict -> {
                        StoredRefusal("conflict", code, refusal.params)
                    }

                    is TryLater, is Unavailable -> {
                        error("unreachable: $refusal is never stored")
                    }
                }
            }
        }
    }

    data class StoredFieldError(
        val field: String,
        val code: String,
        val params: Map<String, Any?> = emptyMap(),
    )

    private companion object {
        const val RESULT = "result"
        const val REFUSAL = "refusal"
    }
}
