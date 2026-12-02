package com.lumeserve.api.platform.files

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class FileTypeTest {
    @Test
    fun `a PNG is recognised by its signature`() {
        FileType.detect(FileBytes.PNG) shouldBe FileType.PNG
    }

    @Test
    fun `a JPEG is recognised by its signature`() {
        FileType.detect(FileBytes.JPEG) shouldBe FileType.JPEG
    }

    @Test
    fun `a WebP is recognised by its RIFF and WEBP marks`() {
        FileType.detect(FileBytes.WEBP) shouldBe FileType.WEBP
    }

    @Test
    fun `a RIFF file that isn't WebP isn't recognised`() {
        FileType.detect("RIFF\u0000\u0000\u0000\u0000WAVEfmt ".toByteArray()).shouldBeNull()
    }

    @Test
    fun `a PDF is recognised by its signature`() {
        FileType.detect(FileBytes.PDF) shouldBe FileType.PDF
    }

    @Test
    fun `anything else isn't recognised`() {
        FileType.detect("<svg xmlns=".toByteArray()).shouldBeNull()
    }

    @Test
    fun `bytes too short for any signature aren't recognised`() {
        FileType.detect(byteArrayOf(0x89.toByte(), 0x50)).shouldBeNull()
    }
}
