package com.lumeserve.api.platform.testing.fixtures

import org.jooq.DSLContext
import org.jooq.ExecuteContext
import org.jooq.ExecuteListener
import org.jooq.Query
import org.jooq.impl.DSL
import org.jooq.impl.DefaultExecuteListenerProvider

/**
 * How Postgres runs the last query [run] sends, in the caller's transaction, when it may neither
 * scan a table nor sort: the tests' tables are so small that it would rather do both than read the
 * index it reads in production.
 */
fun DSLContext.planOf(run: (DSLContext) -> Unit): String {
    val sent = mutableListOf<Query>()
    val listener =
        object : ExecuteListener {
            override fun executeStart(context: ExecuteContext) {
                context.query()?.let(sent::add)
            }
        }
    run(DSL.using(configuration().derive(DefaultExecuteListenerProvider(listener))))
    listOf("enable_seqscan", "enable_sort", "enable_incremental_sort").forEach {
        fetch("select set_config(?, 'off', true)", it)
    }
    return explain(sent.last()).plan()
}
