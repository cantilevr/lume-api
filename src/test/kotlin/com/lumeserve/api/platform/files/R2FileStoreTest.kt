package com.lumeserve.api.platform.files

import com.lumeserve.api.platform.observability.OutsideCalls
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.S3Exception
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID

class R2FileStoreTest {
    private val meters = SimpleMeterRegistry()
    private val store =
        R2FileStore(S3Stand.client, S3Stand.presigner, S3Stand.settings, OutsideCalls(meters))
    private val prefix = "accounts/${UUID.randomUUID()}/"

    @Nested
    inner class SignUpload {
        @Test
        fun `the URL is at the S3 address, for the key, and lasts 10 minutes`() {
            // given
            val key = FileKey("pending/$prefix${UUID.randomUUID()}")

            // when
            val url = store.signUpload(key, "image/png", Duration.ofMinutes(10))

            // then
            url.host shouldBe S3Stand.settings.endpoint.host
            url.port shouldBe S3Stand.settings.endpoint.port
            url.path shouldBe "/${S3Stand.BUCKET}/${key.value}"
            url.query shouldContain "X-Amz-Expires=600"
        }

        @Test
        fun `a file put to the URL, with its type, is stored at the key`() {
            // given
            val key = FileKey("pending/$prefix${UUID.randomUUID()}")
            val url = store.signUpload(key, "image/png", Duration.ofMinutes(10))

            // when
            val status = put(url, "image/png", FileBytes.PNG)

            // then
            status shouldBe 200
            store.describe(key).shouldNotBeNull().size shouldBe FileBytes.PNG.size.toLong()
        }
    }

    @Nested
    inner class Describe {
        @Test
        fun `it reads the size and the first 16 bytes`() {
            // given
            val key = stored(FileBytes.PNG)

            // when
            val file = store.describe(key).shouldNotBeNull()

            // then
            file.key shouldBe key
            file.size shouldBe FileBytes.PNG.size.toLong()
            file.firstBytes shouldBe FileBytes.PNG.copyOf(16)
        }

        @Test
        fun `a file shorter than 16 bytes is read whole`() {
            // given
            val key = stored(FileBytes.PDF)

            // when
            val file = store.describe(key).shouldNotBeNull()

            // then
            file.firstBytes shouldBe FileBytes.PDF
        }

        @Test
        fun `an empty file has no first bytes`() {
            // given
            val key = stored(ByteArray(0))

            // when
            val file = store.describe(key).shouldNotBeNull()

            // then
            file.size shouldBe 0
            file.firstBytes shouldBe ByteArray(0)
        }

        @Test
        fun `nothing at the key is nothing`() {
            store.describe(FileKey("$prefix${UUID.randomUUID()}")).shouldBeNull()
        }
    }

    @Nested
    inner class Copy {
        @Test
        fun `the file is at its final key, and still at the first`() {
            // given
            val from = stored(FileBytes.JPEG)
            val to = FileKey("$prefix${UUID.randomUUID()}.jpg")

            // when
            store.copy(from, to)

            // then
            store.describe(to).shouldNotBeNull().firstBytes shouldBe FileBytes.JPEG.copyOf(16)
            store.describe(from).shouldNotBeNull()
        }

        @Test
        fun `copying from an empty key fails`() {
            shouldThrow<S3Exception> {
                store.copy(
                    FileKey("$prefix${UUID.randomUUID()}"),
                    FileKey("$prefix${UUID.randomUUID()}"),
                )
            }
        }
    }

    @Nested
    inner class Delete {
        @Test
        fun `the file is gone`() {
            // given
            val key = stored(FileBytes.PNG)

            // when
            store.delete(key)

            // then
            store.describe(key).shouldBeNull()
        }
    }

    @Nested
    inner class List {
        @Test
        fun `it lists the prefix's files, each with its size and when it was modified`() {
            // given
            val png = stored(FileBytes.PNG)
            val pdf = stored(FileBytes.PDF)
            stored(FileBytes.PNG, under = "accounts/${UUID.randomUUID()}/")

            // when
            val files = store.list(prefix)

            // then
            files.map { it.key to it.size } shouldContainExactlyInAnyOrder
                listOf(png to FileBytes.PNG.size.toLong(), pdf to FileBytes.PDF.size.toLong())
            files.forEach { it.modifiedAt.shouldNotBeNull() }
        }

        @Test
        fun `an empty prefix has no files`() {
            store.list("accounts/${UUID.randomUUID()}/") shouldBe emptyList()
        }
    }

    @Nested
    inner class PublicUrl {
        @Test
        fun `it is the public base address plus the key`() {
            store.publicUrl(FileKey("accounts/a/account/b.png")) shouldBe
                URI.create("https://files.test/accounts/a/account/b.png")
        }

        @Test
        fun `a base address ending in a slash gives one slash`() {
            // given
            val settings = S3Stand.settings.copy(publicBaseUrl = URI.create("https://files.test/"))
            val store =
                R2FileStore(S3Stand.client, S3Stand.presigner, settings, OutsideCalls(meters))

            // when
            val url = store.publicUrl(FileKey("accounts/a/account/b.png"))

            // then
            url shouldBe URI.create("https://files.test/accounts/a/account/b.png")
        }
    }

    @Nested
    inner class SignDownload {
        @Test
        fun `the URL reads the file until it expires`() {
            // given
            val key = stored(FileBytes.PDF)

            // when
            val url = store.signDownload(key, Duration.ofMinutes(5))

            // then
            url.query shouldContain "X-Amz-Expires=300"
            get(url).body() shouldBe FileBytes.PDF
        }
    }

    @Nested
    inner class OutsideCallsRecorded {
        @Test
        fun `each call is timed by its operation and outcome`() {
            // given
            val key = stored(FileBytes.PNG)

            // when
            store.describe(key)

            // then
            timed("head_object", "done") shouldBe 1
            timed("get_object", "done") shouldBe 1
        }

        @Test
        fun `nothing at a key is an answer, not a failure`() {
            // when
            store.describe(FileKey("$prefix${UUID.randomUUID()}"))

            // then
            timed("head_object", "done") shouldBe 1
        }

        @Test
        fun `a call the service refuses is timed as failed`() {
            // when
            runCatching {
                store.copy(
                    FileKey("$prefix${UUID.randomUUID()}"),
                    FileKey("${prefix}x"),
                )
            }

            // then
            timed("copy_object", "failed") shouldBe 1
        }

        private fun timed(
            operation: String,
            outcome: String,
        ): Long =
            meters
                .find(OutsideCalls.NAME)
                .tags("service", "r2", "operation", operation, "outcome", outcome)
                .timer()
                ?.count() ?: 0
    }

    private fun stored(
        bytes: ByteArray,
        under: String = prefix,
    ): FileKey {
        val key = FileKey("$under${UUID.randomUUID()}")
        S3Stand.client.putObject(
            { it.bucket(S3Stand.BUCKET).key(key.value) },
            RequestBody.fromBytes(bytes),
        )
        return key
    }

    private fun put(
        url: URI,
        contentType: String,
        bytes: ByteArray,
    ): Int =
        HttpClient
            .newHttpClient()
            .send(
                HttpRequest
                    .newBuilder(url)
                    .header("Content-Type", contentType)
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes))
                    .build(),
                HttpResponse.BodyHandlers.discarding(),
            ).statusCode()

    private fun get(url: URI): HttpResponse<ByteArray> =
        HttpClient
            .newHttpClient()
            .send(
                HttpRequest.newBuilder(url).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray(),
            )
}

private object S3Stand {
    const val BUCKET = "lume-files"
    private const val PORT = 9090

    private val container: GenericContainer<*> by lazy {
        GenericContainer("adobe/s3mock:5.2.3")
            .withExposedPorts(PORT)
            .waitingFor(Wait.forListeningPort())
            .also { it.start() }
    }

    val settings: FilesSettings by lazy {
        FilesSettings(
            bucket = BUCKET,
            endpoint = URI.create("http://${container.host}:${container.getMappedPort(PORT)}"),
            accessKeyId = "test",
            secretAccessKey = "test",
            publicBaseUrl = URI.create("https://files.test"),
        )
    }

    val client: S3Client by lazy {
        FilesConfig().s3Client(settings).also { s3 -> s3.createBucket { it.bucket(BUCKET) } }
    }

    val presigner by lazy { FilesConfig().s3Presigner(settings) }
}
