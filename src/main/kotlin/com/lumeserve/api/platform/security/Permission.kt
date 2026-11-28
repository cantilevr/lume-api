package com.lumeserve.api.platform.security

import com.lumeserve.api.shared.Module

data class Permission(
    val module: Module,
    val resource: String,
    val verb: String,
) {
    init {
        require(WORD.matches(resource) && WORD.matches(verb)) {
            "A permission is <module>:<resource>:<verb> in lowercase: $resource:$verb"
        }
    }

    val key: String get() = "${module.key}:$resource:$verb"

    override fun toString() = key

    private companion object {
        val WORD = Regex("""[a-z]+(-[a-z]+)*""")
    }
}
