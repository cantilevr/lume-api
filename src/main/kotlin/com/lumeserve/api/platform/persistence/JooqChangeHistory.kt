package com.lumeserve.api.platform.persistence

import com.lumeserve.api.platform.command.InAccount
import com.lumeserve.api.shared.AccountId
import org.jooq.DSLContext
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Component
class JooqChangeHistory(
    private val db: DSLContext,
) : ChangeHistory {
    @Transactional(propagation = Propagation.MANDATORY)
    override fun erase(
        @InAccount account: AccountId,
        table: String,
        ids: Collection<UUID>,
    ): Int =
        checkNotNull(
            db.fetchValue(
                "select platform.erase_changes(?, ?::uuid[])",
                table,
                ids.toTypedArray(),
            ),
        ).let { (it as Number).toInt() }
}
