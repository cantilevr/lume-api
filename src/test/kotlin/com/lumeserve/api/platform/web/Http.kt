package com.lumeserve.api.platform.web

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

class Http(
    private val port: Int,
) {
    private val client = HttpClient.newHttpClient()

    fun get(
        path: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse<String> =
        send(request(path).GET().apply { headers.forEach { (name, value) -> header(name, value) } })

    fun post(
        path: String,
        body: String,
        type: String? = "application/json",
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse<String> =
        send(
            request(path)
                .apply { type?.let { header("Content-Type", it) } }
                .apply { headers.forEach { (name, value) -> header(name, value) } }
                .POST(HttpRequest.BodyPublishers.ofString(body)),
        )

    fun delete(path: String): HttpResponse<String> = send(request(path).DELETE())

    private fun request(path: String) = HttpRequest.newBuilder(URI("http://localhost:$port$path"))

    private fun send(builder: HttpRequest.Builder): HttpResponse<String> =
        client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
}
