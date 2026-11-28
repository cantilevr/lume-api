package com.lumeserve.api.platform.persistence

import com.lumeserve.api.shared.Module
import org.springframework.core.io.ClassPathResource

data class Schema(
    val name: String,
    val location: String,
) {
    val exists: Boolean get() = ClassPathResource(location).exists()

    companion object {
        val platform = Schema("platform", "com/lumeserve/api/platform/persistence/migration")

        fun of(module: Module): Schema {
            val pkg = module.name.lowercase().replace("_", "")
            return Schema(
                module.name.lowercase(),
                "com/lumeserve/api/$pkg/internal/adapter/persistence/migration",
            )
        }

        fun ofModules(): List<Schema> = Module.entries.map(::of).filter { it.exists }
    }
}
