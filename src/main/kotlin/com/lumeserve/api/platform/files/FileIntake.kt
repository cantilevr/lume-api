package com.lumeserve.api.platform.files

import com.lumeserve.api.shared.AccountId
import com.lumeserve.api.shared.InvalidValue
import com.lumeserve.api.shared.Module
import org.springframework.stereotype.Service
import java.net.URI
import java.time.Clock
import java.time.Duration

@Service
class FileIntake(
    private val files: FileStore,
    private val clock: Clock,
) {
    fun prepareUpload(
        account: AccountId,
        rules: FileRules,
        contentType: String,
        size: Long,
    ): Upload {
        val type = rules.checkDeclared(contentType, size)
        val key = FileKeys.pending(account)
        val expiresAt = clock.instant().plus(UPLOAD_TTL)
        return Upload(files.signUpload(key, type.mediaType, UPLOAD_TTL), key, expiresAt)
    }

    fun accept(
        account: AccountId,
        module: Module,
        pendingKey: FileKey,
        rules: FileRules,
    ): FileKey {
        if (!isPendingOf(account, pendingKey)) notUploaded(rules)
        val file = files.describe(pendingKey) ?: notUploaded(rules)
        val type = rules.check(file)
        val final = FileKeys.final(account, module, type)
        if (!files.copy(file, final, type)) notUploaded(rules)
        return final
    }

    fun unused(
        account: AccountId,
        module: Module,
        current: Set<FileKey>,
    ): List<FileKey> {
        val before = clock.instant().minus(KEPT_UNUSED)
        return files
            .list(FileKeys.prefix(account, module))
            .filter { it.key !in current && !it.modifiedAt.isAfter(before) }
            .map { it.key }
    }

    fun delete(keys: List<FileKey>) = keys.forEach(files::delete)

    fun publicUrl(key: FileKey): URI = files.publicUrl(key)

    private fun notUploaded(rules: FileRules): Nothing = throw InvalidValue(rules.notUploaded)

    private fun isPendingOf(
        account: AccountId,
        key: FileKey,
    ): Boolean {
        val id = key.value.removePrefix(FileKeys.pendingPrefix(account))
        return id != key.value && UUID_SHAPE.matches(id)
    }

    companion object {
        val UPLOAD_TTL: Duration = Duration.ofMinutes(10)
        val KEPT_UNUSED: Duration = Duration.ofDays(1)
        private val UUID_SHAPE =
            Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    }
}
