package com.lumeserve.api.platform.files

object FileBytes {
    val PNG = bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(24) { it.toByte() }
    val JPEG = bytes(0xFF, 0xD8, 0xFF, 0xE0) + ByteArray(24) { it.toByte() }
    val WEBP = "RIFF".toByteArray() + bytes(0x24, 0, 0, 0) + "WEBPVP8 ".toByteArray()
    val PDF = "%PDF-1.7\n".toByteArray()

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
}
