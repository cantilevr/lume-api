package com.lumeserve.api.identity.internal.core.application.port

import java.util.UUID

interface PersonRepository {
    fun find(id: UUID): String?
}
