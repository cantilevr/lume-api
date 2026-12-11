package com.lumeserve.api.account.internal.core.application.service

import com.lumeserve.api.account.internal.core.domain.error.AccountErrors
import com.lumeserve.api.platform.error.ErrorCode
import com.lumeserve.api.platform.error.FieldError
import com.lumeserve.api.platform.error.Invalid
import com.lumeserve.api.platform.files.FileKey
import com.lumeserve.api.platform.files.FileKeys
import com.lumeserve.api.platform.files.FileRules
import com.lumeserve.api.platform.files.FileStore
import com.lumeserve.api.platform.files.FileType
import com.lumeserve.api.platform.files.Upload
import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Service
import java.net.URI
import java.time.Clock
import java.time.Duration

@Service
class LogoFiles(
    private val files: FileStore,
    private val clock: Clock,
) {
    fun prepareUpload(
        account: AccountId,
        contentType: String,
        size: Long,
    ): Upload {
        val type =
            onField({ if (it == AccountErrors.LOGO_WRONG_TYPE) CONTENT_TYPE else SIZE }) {
                RULES.checkDeclared(contentType, size)
            }
        val key = FileKeys.pending(account)
        val expiresAt = clock.instant().plus(UPLOAD_TTL)
        return Upload(files.signUpload(key, type.mediaType, UPLOAD_TTL), key, expiresAt)
    }

    fun accept(
        account: AccountId,
        pendingKey: FileKey,
    ): FileKey {
        if (!isPendingOf(account, pendingKey)) notUploaded()
        val file = files.describe(pendingKey) ?: notUploaded()
        val type = onField({ KEY }) { RULES.check(file) }
        val final = FileKeys.final(account, Module.ACCOUNT, type)
        if (!files.copy(file, final, type)) notUploaded()
        return final
    }

    fun publicUrl(key: FileKey): URI = files.publicUrl(key)

    fun unused(
        account: AccountId,
        current: FileKey?,
    ): List<FileKey> {
        val before = clock.instant().minus(KEPT_UNUSED)
        return files
            .list(FileKeys.prefix(account, Module.ACCOUNT))
            .filter { it.key != current && !it.modifiedAt.isAfter(before) }
            .map { it.key }
    }

    fun delete(keys: List<FileKey>) = keys.forEach(files::delete)

    private fun isPendingOf(
        account: AccountId,
        key: FileKey,
    ): Boolean {
        val id = key.value.removePrefix(FileKeys.pendingPrefix(account))
        return id != key.value && UUID_SHAPE.matches(id)
    }

    private fun <T> onField(
        field: (String) -> String,
        check: () -> T,
    ): T {
        val result = runCatching(check)
        val refused = result.exceptionOrNull() as? InvalidValue ?: return result.getOrThrow()
        throw Invalid(
            listOf(FieldError(field(refused.code), ErrorCode(refused.code), refused.params)),
        )
    }

    private fun notUploaded(): Nothing =
        throw Invalid(listOf(FieldError(KEY, ErrorCode(AccountErrors.LOGO_NOT_UPLOADED))))

    companion object {
        const val MAX_SIZE = 2L * 1024 * 1024
        val TYPES = setOf(FileType.PNG, FileType.JPEG, FileType.WEBP)
        val UPLOAD_TTL: Duration = Duration.ofMinutes(10)
        val KEPT_UNUSED: Duration = Duration.ofDays(1)

        val RULES =
            FileRules(
                TYPES,
                MAX_SIZE,
                AccountErrors.LOGO_WRONG_TYPE,
                AccountErrors.LOGO_TOO_LARGE,
                AccountErrors.LOGO_NOT_UPLOADED,
            )
        private val UUID_SHAPE =
            Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
        private const val CONTENT_TYPE = "contentType"
        private const val SIZE = "size"
        private const val KEY = "key"
    }
}
