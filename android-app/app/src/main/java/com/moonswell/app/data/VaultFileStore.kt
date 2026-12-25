package com.moonswell.app.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Both generations are replaced by rename on the same filesystem. Never rotate an unreadable file. */
internal class VaultFileStore(private val file: File) {
    private val backup = File(file.parentFile, file.name + ".previous")
    private var previous: String? = null
    private var writable = false

    fun <T> load(decode: (String) -> T): T? {
        writable = false
        previous = null
        var error: Exception? = null
        for (candidate in listOf(file, backup)) {
            if (!candidate.exists()) continue
            try {
                val raw = candidate.readText()
                val parsed = decode(raw)
                previous = raw
                writable = true
                return parsed
            } catch (failure: Exception) {
                error = failure
            }
        }
        if (error != null) throw IOException("Unreadable vault", error)
        writable = true
        return null
    }

    fun protectMigrationSource(encryptedSnapshot: String) {
        check(writable)
        val backup = File(file.parentFile, file.name + ".before-102")
        if (!backup.exists()) atomicReplace(backup, encryptedSnapshot)
    }

    fun save(text: String, migratingCredentials: Boolean = false) {
        check(writable) { "Unreadable vault" }
        // A legacy generation may contain plaintext. Back up the encrypted migration itself.
        val safeBackup = if (migratingCredentials) text else previous ?: text
        atomicReplace(backup, safeBackup)
        atomicReplace(file, text)
        previous = text
    }

    private fun atomicReplace(target: File, text: String) {
        val tmp = File.createTempFile("vault-", ".tmp", target.parentFile)
        try {
            FileOutputStream(tmp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }
}
