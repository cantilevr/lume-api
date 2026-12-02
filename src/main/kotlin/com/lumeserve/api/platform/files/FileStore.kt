package com.lumeserve.api.platform.files

import java.net.URI
import java.time.Duration

interface FileStore {
    fun signUpload(
        key: FileKey,
        contentType: String,
        ttl: Duration,
    ): URI

    fun describe(key: FileKey): StoredFile?

    fun copy(
        file: StoredFile,
        to: FileKey,
        type: FileType,
    ): Boolean

    fun delete(key: FileKey)

    fun list(prefix: String): List<StoredFileInfo>

    fun publicUrl(key: FileKey): URI

    fun signDownload(
        key: FileKey,
        ttl: Duration,
    ): URI
}
