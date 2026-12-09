package com.lumeserve.api.platform.persistence

import org.postgresql.util.PSQLException
import org.springframework.dao.DuplicateKeyException

fun DuplicateKeyException.violates(constraint: String): Boolean =
    generateSequence<Throwable>(this) { it.cause }
        .filterIsInstance<PSQLException>()
        .any { it.serverErrorMessage?.constraint == constraint }
