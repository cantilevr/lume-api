package com.lumeserve.api.platform.files

import java.net.URI
import java.time.Instant

data class Upload(
    val url: URI,
    val key: FileKey,
    val expiresAt: Instant,
)
