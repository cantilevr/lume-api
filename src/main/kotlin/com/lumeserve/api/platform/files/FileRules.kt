package com.lumeserve.api.platform.files

import com.lumeserve.api.shared.InvalidValue

class FileRules(
    val types: Set<FileType>,
    val maxSize: Long,
    private val wrongType: String,
    private val tooLarge: String,
    val notUploaded: String,
) {
    fun checkDeclared(
        contentType: String,
        size: Long,
    ): FileType = checked(FileType.ofMediaType(contentType), size)

    fun check(file: StoredFile): FileType = checked(FileType.detect(file.firstBytes), file.size)

    private fun checked(
        type: FileType?,
        size: Long,
    ): FileType {
        if (type == null || type !in types) {
            throw InvalidValue(wrongType, mapOf("allowed" to types.map { it.mediaType }))
        }
        if (size > maxSize) throw InvalidValue(tooLarge, mapOf("max" to maxSize))
        return type
    }
}
