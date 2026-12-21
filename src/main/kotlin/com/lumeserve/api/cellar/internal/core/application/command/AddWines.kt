package com.lumeserve.api.cellar.internal.core.application.command

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.lumeserve.api.cellar.internal.core.application.permission.CellarPermissions
import com.lumeserve.api.cellar.internal.core.application.service.Added
import com.lumeserve.api.cellar.internal.core.application.service.NewWine
import com.lumeserve.api.cellar.internal.core.application.service.NotAdded
import com.lumeserve.api.cellar.internal.core.application.service.WineStore
import com.lumeserve.api.cellar.internal.core.application.view.WineView
import com.lumeserve.api.cellar.internal.core.domain.error.CellarErrors
import com.lumeserve.api.platform.command.CommandJson.StoredRefusal
import com.lumeserve.api.platform.command.CommandUseCase
import com.lumeserve.api.platform.command.ForAccount
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.error.Refusal
import com.lumeserve.api.shared.AccountId
import org.springframework.stereotype.Component
import tools.jackson.databind.annotation.JsonDeserialize
import tools.jackson.databind.annotation.JsonSerialize
import tools.jackson.databind.util.StdConverter
import com.lumeserve.api.platform.command.Command as PlatformCommand

@Component
class AddWines(
    private val store: WineStore,
) : CommandUseCase<AddWines.Command, List<AddWineResult>> {
    override val permission = CellarPermissions.WINES_ADD

    override fun execute(input: Command): List<AddWineResult> {
        checkCount(input.wines.size + input.refused.size)
        val outcomes =
            store.addAll(input.account, input.wines).map { outcome ->
                when (outcome) {
                    is Added -> {
                        AddedWine(
                            outcome.index,
                            WineView.from(outcome.record, sheetUrl = null),
                        )
                    }

                    is NotAdded -> {
                        RefusedWine(outcome.index, onRequest(outcome.refusal))
                    }
                }
            }
        return (outcomes + input.refused).sortedBy { it.index }
    }

    private fun checkCount(count: Int) {
        val refused =
            when {
                count == 0 -> {
                    FieldError(WINES, ErrorCode(CellarErrors.WINES_REQUIRED))
                }

                count > MAX -> {
                    FieldError(
                        WINES,
                        ErrorCode(CellarErrors.WINES_TOO_MANY),
                        mapOf("max" to MAX),
                    )
                }

                else -> {
                    return
                }
            }
        throw Invalid(listOf(refused))
    }

    private fun onRequest(refusal: Refusal): Refusal =
        if (refusal is Invalid) ListingFields.onRequest(refusal) else refusal

    data class Command(
        override val account: AccountId,
        val wines: List<NewWine>,
        val refused: List<RefusedWine>,
    ) : PlatformCommand<List<AddWineResult>>,
        ForAccount

    companion object {
        const val MAX = 50
        private const val WINES = "wines"
    }
}

@JsonTypeInfo(use = JsonTypeInfo.Id.DEDUCTION)
@JsonSubTypes(JsonSubTypes.Type(AddedWine::class), JsonSubTypes.Type(RefusedWine::class))
sealed interface AddWineResult {
    val index: Int
}

data class AddedWine(
    override val index: Int,
    val wine: WineView,
) : AddWineResult

data class RefusedWine(
    override val index: Int,
    @get:JsonSerialize(converter = RefusalToStored::class)
    @param:JsonDeserialize(converter = StoredToRefusal::class)
    val refusal: Refusal,
) : AddWineResult

private class RefusalToStored : StdConverter<Refusal, StoredRefusal>() {
    override fun convert(value: Refusal): StoredRefusal = StoredRefusal.of(value)
}

private class StoredToRefusal : StdConverter<StoredRefusal, Refusal>() {
    override fun convert(value: StoredRefusal): Refusal = value.refusal()
}
