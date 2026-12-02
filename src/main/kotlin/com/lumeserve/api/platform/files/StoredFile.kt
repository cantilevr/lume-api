package com.lumeserve.api.platform.files

import java.time.Instant

class StoredFile(
    val key: FileKey,
    val size: Long,
    val firstBytes: ByteArray,
    val etag: String,
)

data class StoredFileInfo(
    val key: FileKey,
    val size: Long,
    val modifiedAt: Instant,
)
