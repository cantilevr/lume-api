package com.lumeserve.api.platform.files

import com.lumeserve.api.shared.InvalidValue

class FileRules(
    val types: Set<FileType>,
    val maxSize: Long,
    private val wrongType: String,
    private val tooLarge: String,
) {
    fun check(file: StoredFile): FileType {
        val type = FileType.detect(file.firstBytes)?.takeIf { it in types }
        if (type == null) {
            throw InvalidValue(wrongType, mapOf("allowed" to types.map { it.mediaType }))
        }
        if (file.size > maxSize) throw InvalidValue(tooLarge, mapOf("max" to maxSize))
        return type
    }
}
