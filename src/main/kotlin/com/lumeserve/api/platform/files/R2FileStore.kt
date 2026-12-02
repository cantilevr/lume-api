package com.lumeserve.api.platform.files

import com.lumeserve.api.platform.observability.OutsideCall
import com.lumeserve.api.platform.observability.OutsideCalls
import com.lumeserve.api.platform.observability.OutsideCalls.Outcome
import org.springframework.stereotype.Component
import software.amazon.awssdk.awscore.exception.AwsServiceException
import software.amazon.awssdk.core.sync.ResponseTransformer
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response
import software.amazon.awssdk.services.s3.presigner.S3Presigner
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

    override fun describe(key: FileKey): StoredFile? {
        val head =
            call("head_object", missingIsAnAnswer = true) {
                s3.headObject { it.bucket(settings.bucket).key(key.value) }.let {
                    it.sdkHttpResponse().statusCode() to it
                }
            } ?: return null
        val size = head.contentLength()
        return StoredFile(key, size, if (size == 0L) ByteArray(0) else firstBytes(key))
    }

    override fun copy(
        from: FileKey,
        to: FileKey,
    ) {
        call("copy_object") {
            s3
                .copyObject {
                    it
                        .sourceBucket(settings.bucket)
                        .sourceKey(from.value)
                        .destinationBucket(settings.bucket)
                        .destinationKey(to.value)
                }.sdkHttpResponse()
                .statusCode() to Unit
        }
    }

    override fun delete(key: FileKey) {
        call("delete_object") {
            s3
                .deleteObject { it.bucket(settings.bucket).key(key.value) }
                .sdkHttpResponse()
                .statusCode() to Unit
        }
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

    private fun firstBytes(key: FileKey): ByteArray =
        call("get_object") {
            s3
                .getObject(
                    { it.bucket(settings.bucket).key(key.value).range(FIRST_BYTES) },
                    ResponseTransformer.toBytes(),
                ).let { it.response().sdkHttpResponse().statusCode() to it.asByteArray() }
        }.take(FileType.SIGNATURE_LENGTH).toByteArray()

    private fun listPage(
        prefix: String,
        token: String?,
    ): ListObjectsV2Response =
        call("list_objects") {
            s3
                .listObjectsV2 {
                    it.bucket(settings.bucket).prefix(prefix).continuationToken(token)
                }.let { it.sdkHttpResponse().statusCode() to it }
        }

    private fun <T : Any> call(
        operation: String,
        request: () -> Pair<Int, T>,
    ): T = checkNotNull(call(operation, missingIsAnAnswer = false, request))

    private fun <T : Any> call(
        operation: String,
        missingIsAnAnswer: Boolean,
        request: () -> Pair<Int, T>,
    ): T? {
        val started = System.nanoTime()
        val result = runCatching(request)
        val elapsed = Duration.ofNanos(System.nanoTime() - started)
        val status =
            result
                .map {
                    it.first
                }.getOrElse { (it as? AwsServiceException)?.statusCode() }
        val missing = missingIsAnAnswer && status == NOT_FOUND
        val outcome = if (result.isSuccess || missing) Outcome.DONE else Outcome.FAILED
        outsideCalls.record(OutsideCall(SERVICE, operation, outcome, status, elapsed))
        return if (missing) null else result.getOrThrow().second
    }

    private companion object {
        const val SERVICE = "r2"
        const val NOT_FOUND = 404
        const val FIRST_BYTES = "bytes=0-${FileType.SIGNATURE_LENGTH - 1}"
    }
}
