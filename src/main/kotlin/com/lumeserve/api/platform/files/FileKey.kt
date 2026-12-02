package com.lumeserve.api.platform.files

@JvmInline
value class FileKey(
    val value: String,
) {
    override fun toString() = value
}
