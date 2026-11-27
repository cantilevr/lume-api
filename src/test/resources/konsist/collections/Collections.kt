package com.lumeserve.api.account.internal.core.application.service

class AccountStore(val ids: MutableList<String>, val names: List<String>) {
    val byId: HashMap<String, String> = HashMap()
    val all: Map<String, String> = emptyMap()
    private val cache: MutableMap<String, String> = mutableMapOf()

    fun add(names: MutableSet<String>): List<String> = names.toList()

    fun copy(names: Set<String>): ArrayList<String> = ArrayList(names)

    fun read(names: Collection<String>): Set<String> = names.toSet()

    private fun internal(names: MutableList<String>): MutableList<String> = names
}

class Reader(names: MutableList<String>) {
    val count = names.size
}
