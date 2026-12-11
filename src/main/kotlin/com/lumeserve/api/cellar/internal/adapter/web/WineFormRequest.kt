package com.lumeserve.api.cellar.internal.adapter.web

interface WineFormRequest {
    val producer: String?
    val region: String?
    val grapes: List<String>
    val vintage: Int?
    val alcohol: Int?
    val name: Map<String, String>?
    val notes: Map<String, String>?
}
