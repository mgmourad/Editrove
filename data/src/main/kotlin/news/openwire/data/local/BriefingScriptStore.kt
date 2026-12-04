// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.data.local

import android.content.Context
import java.io.File
import kotlinx.serialization.json.Json
import news.openwire.domain.audio.AudioBriefingScript

/**
 * The last briefing's script, kept on the device: playing the same briefing again (the same
 * stories, presenter, length and language, within a few hours) reads exactly the same words
 * and doesn't fetch or summarise its stories again. A different set of stories is a new
 * briefing with a new script. One file, overwritten; nothing leaves the phone.
 */
class BriefingScriptStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "briefing_script.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** The stored script, if it can be read and is younger than [maxAgeMs]. */
    fun load(nowMs: Long, maxAgeMs: Long = MAX_AGE_MS): AudioBriefingScript? = runCatching {
        if (!file.exists()) return null
        json.decodeFromString(AudioBriefingScript.serializer(), file.readText())
    }.getOrNull()?.takeIf { nowMs - it.createdAt in 0..maxAgeMs }

    fun save(script: AudioBriefingScript) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(AudioBriefingScript.serializer(), script))
            tmp.renameTo(file)
        }
    }

    companion object {
        /** After this, the same stories are introduced afresh (the greeting and the date may no longer fit). */
        const val MAX_AGE_MS = 3 * 60 * 60 * 1000L
    }
}
