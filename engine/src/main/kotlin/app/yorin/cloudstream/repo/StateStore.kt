package app.yorin.cloudstream.repo

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import java.io.File

/** The companion's own state (repositories and installed extensions) as one JSON file, written atomically. */
class StateStore(private val file: File) {
    private val mapper = jacksonObjectMapper().apply {
        configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    }

    @Synchronized
    fun load(): CompanionState {
        if (!file.exists()) return CompanionState()
        return try {
            mapper.readValue(file)
        } catch (_: Exception) {
            CompanionState()
        }
    }

    @Synchronized
    fun save(state: CompanionState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(mapper.writeValueAsBytes(state))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}
