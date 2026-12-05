package com.lumeserve.api.platform.files

import com.lumeserve.api.platform.error.PlatformErrors.SERVER_UNAVAILABLE
import com.lumeserve.api.platform.error.Unavailable
import com.lumeserve.api.platform.observability.OutsideCall
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.observability.OutsideCalls.Outcome
import org.springframework.stereotype.Component
import software.amazon.awssdk.awscore.exception.AwsServiceException
import software.amazon.awssdk.core.ResponseInputStream
import software.amazon.awssdk.core.SdkResponse
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException
import software.amazon.awssdk.core.exception.ApiCallTimeoutException
import software.amazon.awssdk.core.exception.SdkClientException
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response
import software.amazon.awssdk.services.s3.model.MetadataDirective
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import java.io.IOException
import java.net.URI
import java.time.Duration

@Component
class R2FileStore(
    private val s3: S3Client,
    private val presigner: S3Presigner,
    private val settings: FilesSettings,
    private val outsideCalls: OutsideCalls,
) : FileStore {
    override fun signUpload(
        key: FileKey,
        contentType: String,
        ttl: Duration,
    ): URI =
        presigner
            .presignPutObject { presign ->
                presign.signatureDuration(ttl).putObjectRequest {
                    it.bucket(settings.bucket).key(key.value).contentType(contentType)
                }
            }.url()
            .toURI()

    override fun describe(key: FileKey): StoredFile? =
        orNullWhenGone("head_object") {
            s3.headObject { it.bucket(settings.bucket).key(key.value) }
        }?.let { head ->
            val size = head.contentLength()
            val firstBytes = if (size == 0L) ByteArray(0) else firstBytes(key, head.eTag())
            firstBytes?.let { StoredFile(key, size, it, head.eTag()) }
        }

    override fun copy(
        file: StoredFile,
        to: FileKey,
        type: FileType,
    ): Boolean =
        orNullWhenGone("copy_object") {
            s3.copyObject {
                it
                    .sourceBucket(settings.bucket)
                    .sourceKey(file.key.value)
                    .copySourceIfMatch(file.etag)
                    .destinationBucket(settings.bucket)
                    .destinationKey(to.value)
                    .metadataDirective(MetadataDirective.REPLACE)
                    .contentType(type.mediaType)
            }
        } != null

    override fun delete(key: FileKey) {
        call("delete_object") { s3.deleteObject { it.bucket(settings.bucket).key(key.value) } }
    }

    override fun list(prefix: String): List<StoredFileInfo> =
        generateSequence(listPage(prefix, null)) { page ->
            page.nextContinuationToken()?.let { listPage(prefix, it) }
        }.flatMap { page ->
            page.contents().map { StoredFileInfo(FileKey(it.key()), it.size(), it.lastModified()) }
        }.toList()

    override fun publicUrl(key: FileKey): URI =
        URI.create("${settings.publicBaseUrl.toString().trimEnd('/')}/${key.value}")

    override fun signDownload(
        key: FileKey,
        ttl: Duration,
    ): URI =
        presigner
            .presignGetObject { presign ->
                presign.signatureDuration(ttl).getObjectRequest {
                    it.bucket(settings.bucket).key(key.value)
                }
            }.url()
            .toURI()

    private fun firstBytes(
        key: FileKey,
        etag: String,
    ): ByteArray? =
        orNullWhenGone("get_object") {
            s3.getObject {
                it
                    .bucket(settings.bucket)
                    .key(key.value)
                    .ifMatch(etag)
                    .range(FIRST_BYTES)
            }
        }?.use { body ->
            runCatching { body.readNBytes(FileType.SIGNATURE_LENGTH) }
                .onFailure { if (it is IOException) throw Unavailable(SERVER_UNAVAILABLE, it) }
                .getOrThrow()
        }

    private fun listPage(
        prefix: String,
        token: String?,
    ): ListObjectsV2Response =
        call("list_objects") {
            s3.listObjectsV2 { it.bucket(settings.bucket).prefix(prefix).continuationToken(token) }
        }

    private fun <T : Any> orNullWhenGone(
        operation: String,
        request: () -> T,
    ): T? =
        runCatching { call(operation, request) }
            .recoverCatching { if (statusOf(it) in GONE) null else throw it }
            .getOrThrow()

    private fun <T : Any> call(
        operation: String,
        request: () -> T,
    ): T {
        val started = System.nanoTime()
        val result = runCatching(request)
        val status = result.fold(::statusOf, ::statusOf)
        val outcome = if (result.isSuccess || status in GONE) Outcome.DONE else Outcome.FAILED
        val elapsed = Duration.ofNanos(System.nanoTime() - started)
        outsideCalls.record(OutsideCall(SERVICE, operation, outcome, status, elapsed))
        return result
            .onFailure { if (isUnavailable(it)) throw Unavailable(SERVER_UNAVAILABLE, it) }
            .getOrThrow()
    }

    private companion object {
        const val SERVICE = "r2"
        const val FIRST_BYTES = "bytes=0-${FileType.SIGNATURE_LENGTH - 1}"
        val GONE = setOf(404, 412)
    }
}

private const val SERVER_ERRORS = 500

private fun isUnavailable(failure: Throwable): Boolean =
    when (failure) {
        is AwsServiceException -> {
            failure.statusCode() >= SERVER_ERRORS
        }

        is ApiCallTimeoutException, is ApiCallAttemptTimeoutException -> {
            true
        }

        is SdkClientException -> {
            generateSequence(
                failure.cause,
            ) { it.cause }.any { it is IOException }
        }

        else -> {
            false
        }
    }

private fun statusOf(answer: Any): Int? =
    when (answer) {
        is SdkResponse -> {
            answer.sdkHttpResponse().statusCode()
        }

        is ResponseInputStream<*> -> {
            (answer.response() as? SdkResponse)?.sdkHttpResponse()?.statusCode()
        }

        is AwsServiceException -> {
            answer.statusCode()
        }

        else -> {
            null
        }
    }
