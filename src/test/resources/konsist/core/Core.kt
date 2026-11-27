package com.lumeserve.api.account.internal.core.application.query

import org.jooq.DSLContext
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.stereotype.Service

class GetAccount(val dsl: DSLContext)
