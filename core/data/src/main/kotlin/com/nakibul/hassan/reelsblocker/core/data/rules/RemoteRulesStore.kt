package com.nakibul.hassan.reelsblocker.core.data.rules

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the last accepted signed rules envelope, exactly as downloaded, so it can be re-verified on
 * every start (ADR-049). Lives in `noBackupFilesDir`: never part of backups or device transfer.
 */
interface RemoteRulesStore {
    fun readEnvelope(): String?

    fun writeEnvelope(text: String)

    fun lastCheckedAt(): Long?

    fun writeLastCheckedAt(epochMillis: Long)
}

@Singleton
class FileRemoteRulesStore
@Inject
constructor(@ApplicationContext context: Context) : RemoteRulesStore {
    private val dir = File(context.noBackupFilesDir, "rules")
    private val envelope = File(dir, "remote-rules.signed.json")
    private val checked = File(dir, "last-checked")

    override fun readEnvelope(): String? = read(envelope)

    override fun writeEnvelope(text: String) = write(envelope, text)

    override fun lastCheckedAt(): Long? = read(checked)?.trim()?.toLongOrNull()

    override fun writeLastCheckedAt(epochMillis: Long) = write(checked, epochMillis.toString())

    private fun read(file: File): String? =
        try {
            if (file.isFile) file.readText(Charsets.UTF_8) else null
        } catch (_: IOException) {
            null
        }

    /** Write-then-rename, so a crash mid-write never leaves a half file behind. */
    private fun write(
        file: File,
        text: String
    ) {
        try {
            dir.mkdirs()
            val temp = File(dir, file.name + ".tmp")
            temp.writeText(text, Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        } catch (_: IOException) {
            // Best effort: the rules stay active in memory; the next start falls back safely.
        }
    }
}
