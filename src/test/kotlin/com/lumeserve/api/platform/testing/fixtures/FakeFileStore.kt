package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.error.PlatformErrors
import com.lumeserve.api.platform.error.Unavailable
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileStore
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.files.StoredFile
import com.lumeserve.api.platform.files.StoredFileInfo
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Primary
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@TestComponent
@Primary
class FakeFileStore(
    private val clock: Clock,
) : FileStore {
    private val stored = ConcurrentHashMap<FileKey, Stored>()

    private val unavailable = ConcurrentHashMap.newKeySet<FileKey>()
    private val replacedOnDescribe = ConcurrentHashMap.newKeySet<FileKey>()
    private val signed = ConcurrentHashMap<FileKey, Signed>()

    fun unavailableAt(key: FileKey) {
        unavailable += key
    }

    fun replacedOnceDescribed(key: FileKey) {
        replacedOnDescribe += key
    }

    fun signedTypeOf(key: FileKey): String? = signed[key]?.contentType

    fun signedTtlOf(key: FileKey): Duration? = signed[key]?.ttl

    val files: Map<FileKey, StoredFile>
        get() = stored.mapValues { (key, file) -> file.described(key) }

    fun put(
        key: FileKey,
        bytes: ByteArray,
    ) {
        stored[key] = Stored(bytes, null, clock.instant(), UUID.randomUUID().toString())
    }

    fun typeOf(key: FileKey): FileType? = stored[key]?.type

    override fun signUpload(
        key: FileKey,
        contentType: String,
        ttl: Duration,
    ): URI {
        signed[key] = Signed(contentType, ttl)
        return URI.create("$UPLOADS/${key.value}")
    }

    override fun describe(key: FileKey): StoredFile? {
        if (key in unavailable) throw Unavailable(PlatformErrors.SERVER_UNAVAILABLE)
        val described = stored[key]?.described(key)
        if (described != null &&
            replacedOnDescribe.remove(key)
        ) {
            put(key, stored.getValue(key).bytes)
        }
        return described
    }

    override fun copy(
        file: StoredFile,
        to: FileKey,
        type: FileType,
    ): Boolean {
        val source = stored[file.key]?.takeIf { it.etag == file.etag } ?: return false
        stored[to] = Stored(source.bytes, type, clock.instant(), UUID.randomUUID().toString())
        return true
    }

    override fun delete(key: FileKey) {
        stored.remove(key)
    }

    override fun list(prefix: String): List<StoredFileInfo> =
        stored
            .filterKeys { it.value.startsWith(prefix) }
            .map { (key, file) -> StoredFileInfo(key, file.bytes.size.toLong(), file.modifiedAt) }

    override fun publicUrl(key: FileKey): URI = URI.create("$PUBLIC/${key.value}")

    override fun signDownload(
        key: FileKey,
        ttl: Duration,
    ): URI = URI.create("$DOWNLOADS/${key.value}")

    private data class Signed(
        val contentType: String,
        val ttl: Duration,
    )

    private class Stored(
        val bytes: ByteArray,
        val type: FileType?,
        val modifiedAt: Instant,
        val etag: String,
    ) {
        fun described(key: FileKey) =
            StoredFile(
                key,
                bytes.size.toLong(),
                bytes.copyOf(minOf(bytes.size, FileType.SIGNATURE_LENGTH)),
                etag,
            )
    }

    private companion object {
        const val UPLOADS = "https://uploads.test"
        const val DOWNLOADS = "https://downloads.test"
        const val PUBLIC = "https://files.test"
    }
}
