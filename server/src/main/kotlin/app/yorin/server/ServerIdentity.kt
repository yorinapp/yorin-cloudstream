package app.yorin.server

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/** The server's id and token, kept in `server.json` until the user resets the token. */
data class ServerIdentity(val serverId: String, val token: String) {
    companion object {
        private val mapper = jacksonObjectMapper()

        /** 32 random bytes as 43 URL-safe characters, as in Bridge v1. */
        fun newToken(): String = ByteArray(32).also { SecureRandom().nextBytes(it) }.let {
            Base64.getUrlEncoder().withoutPadding().encodeToString(it)
        }

        fun loadOrCreate(file: File, resetToken: Boolean = false): ServerIdentity {
            val existing = if (file.isFile) runCatching { mapper.readValue<ServerIdentity>(file) }.getOrNull() else null
            val identity = when {
                existing == null -> ServerIdentity(UUID.randomUUID().toString(), newToken())
                resetToken -> existing.copy(token = newToken())
                else -> return existing
            }
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(mapper.writeValueAsBytes(identity))
            tmp.setReadable(false, false)
            tmp.setReadable(true, true)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
            return identity
        }
    }
}
