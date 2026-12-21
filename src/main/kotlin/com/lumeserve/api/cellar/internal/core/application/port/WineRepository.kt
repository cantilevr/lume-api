package com.lumeserve.api.cellar.internal.core.application.port

import com.lumeserve.api.cellar.internal.core.domain.Grapes
import com.lumeserve.api.cellar.internal.core.domain.Producer
import com.lumeserve.api.cellar.internal.core.domain.Vintage
import com.lumeserve.api.cellar.internal.core.domain.Wine
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.web.Page
import com.lumeserve.api.platform.web.PageRequest
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.ListingId

interface WineRepository {
    fun find(
        account: AccountId,
        id: ListingId,
    ): Wine?

    fun lock(
        account: AccountId,
        id: ListingId,
    ): Wine?

    fun page(
        account: AccountId,
        request: PageRequest,
        query: WineQuery,
    ): Page<Wine>

    fun count(
        account: AccountId,
        query: WineQuery,
    ): Long

    fun countPublished(
        account: AccountId,
        ids: List<ListingId>,
    ): Long

    fun insert(wine: Wine)

    fun update(wine: Wine): Wine?

    fun delete(
        account: AccountId,
        id: ListingId,
        version: Long,
    ): Boolean

    fun suggest(
        account: AccountId,
        field: SuggestionField,
        prefix: String,
    ): List<String>

    fun filters(account: AccountId): WineFilters

    fun sheetKeys(account: AccountId): Set<FileKey>

    fun findSame(
        account: AccountId,
        producer: Producer,
        vintage: Vintage?,
        except: ListingId?,
    ): List<ListingId>

    fun producersAlike(
        account: AccountId,
        producer: Producer,
        others: List<Producer>,
    ): List<Int>

    fun grapesAlike(
        account: AccountId,
        grapes: Grapes,
    ): Boolean
}
