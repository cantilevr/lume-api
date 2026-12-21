package com.lumeserve.api.cellar.internal.core.application.service

import com.lumeserve.api.cellar.internal.core.domain.WineFacts
import com.lumeserve.api.listing.NewListing

data class NewWine(
    val index: Int,
    val facts: WineFacts,
    val listing: NewListing,
)
