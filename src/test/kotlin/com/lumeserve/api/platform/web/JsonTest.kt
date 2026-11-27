package com.lumeserve.api.platform.web

import com.lumeserve.fixture.web.RefusingController
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import tools.jackson.databind.json.JsonMapper

@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(RefusingController::class)
class JsonTest(
    @LocalServerPort port: Int,
) {
    private val http = Http(port)
    private val json = JsonMapper.builder().build()

    @Test
    fun `value classes, moments and empty fields are written as json md says`() {
        val response = http.get("/fixture/things/$ID")

        response.statusCode() shouldBe 200
        json.readTree(response.body()) shouldBe
            json.readTree(
                """{"id":"$ID","madeAt":"2026-11-25T14:03:00Z","displayName":null,"count":1}""",
            )
    }

    @Test
    fun `value classes and moments are read back as they are written`() {
        val body =
            """{"id":"$ID","madeAt":"2026-11-25T15:03:00+01:00","displayName":"Ana","count":2}"""

        val response = http.post("/fixture/things", body)

        response.statusCode() shouldBe 200
        json.readTree(response.body()) shouldBe
            json.readTree(
                """{"id":"$ID","madeAt":"2026-11-25T14:03:00Z","displayName":"Ana","count":2}""",
            )
    }

    private companion object {
        const val ID = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b"
    }
}
