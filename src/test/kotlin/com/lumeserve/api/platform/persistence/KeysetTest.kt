package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.testing.IntegrationTest
import com.lumeserve.api.platform.testing.fixtures.TestDatabase
import com.lumeserve.api.platform.testing.fixtures.module.SortedWidget
import com.lumeserve.api.platform.testing.fixtures.module.Widgets
import com.lumeserve.api.platform.testing.fixtures.module.jooq.tables.references.WIDGET
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.shared.AccountId
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import java.util.UUID

@IntegrationTest
@SpringBootTest
@Import(TestDatabase::class)
class KeysetTest(
    private val widgets: Widgets,
) {
    private val keyset = Keyset(listOf(WIDGET.COLOUR, WIDGET.SIZE), WIDGET.ID)

    @Test
    fun `sorts empty values last, column by column`() {
        // given
        val account = AccountId(UUID.randomUUID())
        val added = everyCombination(account)

        // when
        val sorted = widgets.sorted(account, keyset, after = null, limit = added.size)

        // then
        sorted.map { it.colour to it.size } shouldContainExactly
            listOf(
                "blue" to 1,
                "blue" to 1,
                "blue" to 2,
                "blue" to null,
                "blue" to null,
                "red" to 1,
                "red" to 2,
                "red" to null,
                null to 1,
                null to 1,
                null to 2,
                null to null,
                null to null,
            )
    }

    @Test
    fun `pages through every row once, whichever value a page ends on`() {
        // given
        val account = AccountId(UUID.randomUUID())
        val added = everyCombination(account)
        val sorted = widgets.sorted(account, keyset, after = null, limit = added.size)

        // when
        val pages = (1..3).map { limit -> pageThrough(account, limit, most = added.size + 1) }

        // then
        pages.forEach { paged -> paged shouldContainExactly sorted }
    }

    private fun everyCombination(account: AccountId): List<SortedWidget> =
        listOf(
            "red" to null,
            null to 2,
            "blue" to 1,
            null to null,
            "blue" to null,
            "red" to 1,
            null to 1,
            "blue" to 2,
            null to null,
            "red" to 2,
            "blue" to null,
            null to 1,
            "blue" to 1,
        ).map { (colour, size) -> widgets.addSorted(account, colour, size) }

    private fun pageThrough(
        account: AccountId,
        limit: Int,
        most: Int,
    ): List<SortedWidget> {
        val seen = mutableListOf<SortedWidget>()
        var after: Cursor? = null
        repeat(most) {
            val position = after?.decode(SORT, NO_FILTERS, keyset.sortValues)
            val page = widgets.sorted(account, keyset, position, limit)
            seen += page
            if (page.size < limit) return seen
            after = cursorAfter(page.last())
        }
        return seen
    }

    private fun cursorAfter(widget: SortedWidget): Cursor =
        Cursor.encode(SORT, NO_FILTERS, listOf(widget.colour, widget.size?.toString()), widget.id)

    private companion object {
        const val SORT = "colour"
        val NO_FILTERS = emptyMap<String, String>()
    }
}
