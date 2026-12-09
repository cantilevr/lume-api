package com.lumeserve.api.cellar.internal.core.domain

data class WineFacts(
    val producer: Producer? = null,
    val region: Region? = null,
    val grapes: Grapes = Grapes.NONE,
    val vintage: Vintage? = null,
    val alcohol: Alcohol? = null,
)
