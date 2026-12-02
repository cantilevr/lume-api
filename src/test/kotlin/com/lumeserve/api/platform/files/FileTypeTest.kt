package com.lumeserve.api.platform.files

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class FileTypeTest {
    @Nested
    inner class Detect {
        @Test
        fun `a PNG is recognised by its signature`() {
            // when
            val type = FileType.detect(FileBytes.PNG)

            // then
            type shouldBe FileType.PNG
        }

        @Test
        fun `a JPEG is recognised by its signature`() {
            // when
            val type = FileType.detect(FileBytes.JPEG)

            // then
            type shouldBe FileType.JPEG
        }

        @Test
        fun `a WebP is recognised by its RIFF and WEBP marks`() {
            // when
            val type = FileType.detect(FileBytes.WEBP)

            // then
            type shouldBe FileType.WEBP
        }

        @Test
        fun `a RIFF file that isn't WebP isn't recognised`() {
            // given
            val wave = "RIFF\u0000\u0000\u0000\u0000WAVEfmt ".toByteArray()

            // when
            val type = FileType.detect(wave)

            // then
            type.shouldBeNull()
        }

        @Test
        fun `a PDF is recognised by its signature`() {
            // when
            val type = FileType.detect(FileBytes.PDF)

            // then
            type shouldBe FileType.PDF
        }

        @Test
        fun `anything else isn't recognised`() {
            // when
            val type = FileType.detect("<svg xmlns=".toByteArray())

            // then
            type.shouldBeNull()
        }

        @Test
        fun `bytes too short for any signature aren't recognised`() {
            // when
            val type = FileType.detect(byteArrayOf(0x89.toByte(), 0x50))

            // then
            type.shouldBeNull()
        }
    }

    @Nested
    inner class OfMediaType {
        @Test
        fun `a media type is matched whatever its case and spaces`() {
            // when
            val type = FileType.ofMediaType(" Image/JPEG ")

            // then
            type shouldBe FileType.JPEG
        }

        @Test
        fun `a media type of no file type is nothing`() {
            // when
            val type = FileType.ofMediaType("image/gif")

            // then
            type.shouldBeNull()
        }
    }
}
