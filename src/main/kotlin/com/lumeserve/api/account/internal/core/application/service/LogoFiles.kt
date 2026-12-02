package com.lumeserve.api.account.internal.core.application.service

import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileStore
import org.springframework.stereotype.Service
import java.net.URI

@Service
class LogoFiles(
    private val files: FileStore,
) {
    fun publicUrl(key: FileKey): URI = files.publicUrl(key)
}
