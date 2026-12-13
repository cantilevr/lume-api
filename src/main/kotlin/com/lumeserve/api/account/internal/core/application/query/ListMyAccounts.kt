package com.lumeserve.api.account.internal.core.application.query

import com.lumeserve.api.account.internal.core.application.permission.AccountPermissions
import com.lumeserve.api.account.internal.core.application.service.AccountAccess
import com.lumeserve.api.account.internal.core.application.service.AccountReader
import com.lumeserve.api.account.internal.core.application.service.LogoFiles
import com.lumeserve.api.account.internal.core.application.view.AccountView
import com.lumeserve.api.platform.command.QueryUseCase
import com.lumeserve.api.platform.security.CurrentCall
import com.lumeserve.api.platform.security.PersonActor
import com.lumeserve.api.platform.web.Cursor
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import java.text.Collator
import java.util.Locale
import com.lumeserve.api.platform.command.Query as PlatformQuery

@Component
class ListMyAccounts(
    private val reader: AccountReader,
    private val logos: LogoFiles,
    private val access: AccountAccess,
) : QueryUseCase<ListMyAccounts.Query, Page<AccountView>> {
    override val permission = AccountPermissions.ACCOUNTS_LIST_MINE

    override fun execute(input: Query): Page<AccountView> {
        val actor = CurrentCall.get().actor
        check(actor is PersonActor) { "Only a person has accounts of their own: $actor" }
        val sorted = reader.idsOf(actor.person).map { viewOf(actor, it) }.sortedWith(ORDER)
        return pageOf(sorted, input.page)
    }

    private fun viewOf(
        actor: PersonActor,
        id: AccountId,
    ): AccountView {
        val account = reader.get(id)
        return AccountView.from(
            account,
            account.logo?.let { logos.publicUrl(it).toString() },
            access.permissionsOf(actor, account),
        )
    }

    private fun pageOf(
        sorted: List<AccountView>,
        request: PageRequest,
    ): Page<AccountView> {
        val position = request.after?.decode(SORT, NO_FILTERS, sortValues = 1)
        val remaining =
            position?.let { after -> sorted.dropWhile { compare(it, after) <= 0 } } ?: sorted
        val items = remaining.take(request.limit)
        val next = items.lastOrNull()?.takeIf { remaining.size > items.size }?.let(::cursorAfter)
        return Page(items, next, total = null)
    }

    private fun compare(
        view: AccountView,
        position: Cursor.Position,
    ): Int =
        NAMES.compare(view.name, position.sortValues.single()).takeIf { it != 0 }
            ?: view.id.value
                .toString()
                .compareTo(position.id.toString())

    private fun cursorAfter(view: AccountView): Cursor =
        Cursor.encode(SORT, NO_FILTERS, listOf(view.name), view.id.value)

    data class Query(
        val page: PageRequest,
    ) : PlatformQuery<Page<AccountView>>

    private companion object {
        const val SORT = "name"
        val NO_FILTERS = emptyMap<String, String>()
        val NAMES: Collator =
            Collator.getInstance(Locale.forLanguageTag("pt")).apply { strength = Collator.PRIMARY }
        val ORDER: Comparator<AccountView> =
            compareBy(NAMES) { view: AccountView -> view.name }
                .thenBy { it.id.value.toString() }
    }
}
