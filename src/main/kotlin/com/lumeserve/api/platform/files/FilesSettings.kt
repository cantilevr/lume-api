package com.lumeserve.api.platform.files

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI

@ConfigurationProperties("lume.files")
data class FilesSettings(
    val bucket: String,
    val endpoint: URI,
    val accessKeyId: String,
    val secretAccessKey: String,
    val publicBaseUrl: URI,
)
