package com.lumeserve.api.platform.files

enum class FileType(
    val mediaType: String,
    val extension: String,
    signature: String,
) {
    PNG("image/png", "png", "89 50 4E 47 0D 0A 1A 0A"),
    JPEG("image/jpeg", "jpg", "FF D8 FF"),
    WEBP("image/webp", "webp", "52 49 46 46 ?? ?? ?? ?? 57 45 42 50"),
    PDF("application/pdf", "pdf", "25 50 44 46 2D"),
    ;

    private val signature: List<Byte?> =
        signature.split(' ').map { if (it == ANY) null else it.toInt(HEX).toByte() }

    private fun matches(firstBytes: ByteArray) =
        firstBytes.size >= signature.size &&
            signature.withIndex().all { (at, byte) -> byte == null || firstBytes[at] == byte }

    companion object {
        const val SIGNATURE_LENGTH = 16

        fun detect(firstBytes: ByteArray): FileType? =
            entries.firstOrNull { it.matches(firstBytes) }

        fun ofMediaType(mediaType: String): FileType? =
            entries.firstOrNull { it.mediaType == mediaType.trim().lowercase() }
    }
}

private const val ANY = "??"
private const val HEX = 16
