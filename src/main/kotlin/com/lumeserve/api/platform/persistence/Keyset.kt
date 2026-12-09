package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.web.Cursor
import org.jooq.Condition
import org.jooq.Field
import org.jooq.SortField
import org.jooq.impl.DSL
import java.util.UUID

class Keyset(
    private val columns: List<Field<*>>,
    private val id: Field<UUID?>,
) {
    val sortValues: Int get() = columns.size

    val order: List<SortField<*>> get() = columns.map { it.asc().nullsLast() } + id.asc()

    fun after(position: Cursor.Position?): Condition {
        if (position == null) return DSL.noCondition()
        check(position.sortValues.size == columns.size) {
            "A position with ${position.sortValues.size} sort values, for ${columns.size} columns"
        }
        val values = columns.zip(position.sortValues)
        val steps =
            values.indices.map { step ->
                val (column, value) = values[step]
                DSL.and(equalUpTo(values, step) + after(column, value))
            } + DSL.and(equalUpTo(values, values.size) + id.gt(position.id))
        return DSL.or(steps)
    }

    private fun equalUpTo(
        values: List<Pair<Field<*>, String?>>,
        step: Int,
    ): List<Condition> = values.take(step).map { (column, value) -> equal(column, value) }

    private fun <T> equal(
        column: Field<T>,
        value: String?,
    ): Condition = if (value == null) column.isNull else column.eq(DSL.value(value, column))

    private fun <T> after(
        column: Field<T>,
        value: String?,
    ): Condition =
        if (value ==
            null
        ) {
            DSL.falseCondition()
        } else {
            column.gt(DSL.value(value, column)).or(column.isNull)
        }
}
