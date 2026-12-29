package fr.ibdjournal.app.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.ibdjournal.app.security.Vault
import fr.ibdjournal.app.data.local.restore
import fr.ibdjournal.app.data.local.snapshot
import fr.ibdjournal.app.data.model.BackupData
import fr.ibdjournal.app.notification.TreatmentReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Meal photos present on this phone: how many, and their size. */
data class PhotoSummary(val count: Int, val bytes: Long)

/**
 * Journal backup: export and import are always password-encrypted ([BackupCrypto]).
 * The content comes from the shared module.
 *
 * With the meal photos, the encrypted content is a ZIP archive: [JOURNAL_ENTRY] first, then each
 * photo under the relative path its meal gives.
 */
@OptIn(ExperimentalSerializationApi::class)
@Singleton
class DataBackupManager @Inject constructor(
    private val vault: Vault,
    private val reminders: TreatmentReminderScheduler,
    private val json: Json,
    @ApplicationContext private val context: Context,
) {
    private val photosDir = File(context.filesDir, Vault.PHOTOS_DIR)

    /** Restored photos, encrypted for this phone, until the whole file has been verified. */
    private val incomingDir = File(photosDir, "incoming")

    suspend fun photoSummary(): PhotoSummary = withContext(Dispatchers.IO) {
        val files = photoFiles(vault.requireDatabase().mealDao().getAll().mapNotNull { it.photoPath })
        PhotoSummary(files.size, files.sumOf { it.length() })
    }

    suspend fun exportData(outputStream: OutputStream, password: CharArray, withPhotos: Boolean) =
        withContext(Dispatchers.IO) {
            outputStream.use { output ->
                val backup = vault.requireDatabase().snapshot()
                if (withPhotos) {
                    writeArchive(backup, output.buffered(), password)
                } else {
                    // Streamed writing into the encryption: neither a full JSON string nor a ByteArray copy on the app side.
                    BackupCrypto.encrypt(output.buffered(), password).buffered().use { json.encodeToStream(backup, it) }
                }
            }
        }

    /** Decrypts the photos one by one, in memory only. */
    private suspend fun writeArchive(backup: BackupData, output: OutputStream, password: CharArray) {
        // Kept for the whole export: it goes on if the app locks meanwhile.
        val crypto = vault.photos()
        // Closed only once complete: after an error, the file must not pass for a whole backup.
        val zip = ZipOutputStream(BackupCrypto.encryptChunked(output, password))
        zip.putNextEntry(ZipEntry(JOURNAL_ENTRY))
        json.encodeToStream(backup, zip)
        zip.closeEntry()
        // Photos are already compressed.
        zip.setLevel(Deflater.NO_COMPRESSION)
        for (file in photoFiles(backup.meals.mapNotNull { it.photoUri })) {
            currentCoroutineContext().ensureActive()
            val sealed = file.readBytes()
            // A damaged photo cannot be displayed either: it must not prevent saving the rest.
            val photo = try {
                crypto.decrypt(sealed)
            } catch (_: GeneralSecurityException) {
                continue
            } catch (_: IllegalArgumentException) {
                continue
            }
            zip.putNextEntry(ZipEntry(photoPath(file.name)))
            zip.write(photo)
            zip.closeEntry()
        }
        zip.close()
    }

    /** Files among [paths] that exist: after a restore without them, meals can point to missing photos. */
    private fun photoFiles(paths: List<String>): List<File> =
        paths.distinct().map { File(context.filesDir, it) }.filter { it.parentFile == photosDir && it.isFile }

    private fun photoPath(name: String) = "${Vault.PHOTOS_DIR}/$name"

    /** Reads the start of the file: true if it carries the encrypted backup signature. */
    suspend fun isEncryptedBackup(inputStream: InputStream): Boolean = withContext(Dispatchers.IO) {
        inputStream.use { BackupCrypto.hasMagic(it.readPrefix()) }
    }

    /**
     * Decrypts and decodes the whole file before touching the database: on error, nothing is modified.
     * @throws BackupCrypto.WrongPasswordException wrong password or tampered file
     * @throws BackupCrypto.InvalidBackupException not an encrypted backup
     */
    suspend fun importData(inputStream: InputStream, password: CharArray) = withContext(Dispatchers.IO) {
        try {
            val backup = inputStream.buffered().use { stream ->
                stream.mark(BackupCrypto.MAGIC_SIZE)
                val chunked = BackupCrypto.isChunked(stream.readPrefix())
                stream.reset()
                if (chunked) readArchive(stream, password) else readJournal(stream, password)
            }

            val database = vault.requireDatabase()
            // IDs change on import: first remove the old ones' alarms,
            // then reschedule what the database contains, whether or not the import succeeded.
            reminders.cancelAll()
            try {
                // Before the meals that show them. File names are random and never reused:
                // a photo already there under the same name is the same one.
                incomingDir.listFiles()?.forEach { photo ->
                    if (!photo.renameTo(File(photosDir, photo.name))) throw IOException("Could not restore a photo")
                }
                database.restore(backup)
            } finally {
                reminders.rescheduleAll()
            }
        } finally {
            incomingDir.deleteRecursively()
        }
    }

    private fun readJournal(stream: InputStream, password: CharArray): BackupData {
        val plain = BackupCrypto.decrypt(stream, password)
        return try {
            json.decodeFromStream<BackupData>(plain.inputStream())
        } finally {
            plain.fill(0)
        }
    }

    /** Returns the journal and leaves its photos in [incomingDir], encrypted for this phone. */
    private suspend fun readArchive(stream: InputStream, password: CharArray): BackupData {
        val crypto = vault.photos()
        // Left by an import that was killed.
        incomingDir.deleteRecursively()
        if (!incomingDir.mkdirs()) throw IOException("Could not create the photo directory")

        val content = BackupCrypto.decryptChunked(stream, password)
        val zip = ZipInputStream(content)
        if (zip.nextEntry?.name != JOURNAL_ENTRY) throw BackupCrypto.InvalidBackupException("No journal")
        val backup = json.decodeFromStream<BackupData>(zip)
        val expected = backup.meals.mapNotNull { it.photoUri }.toSet()
        while (true) {
            currentCoroutineContext().ensureActive()
            val path = zip.nextEntry?.name ?: break
            val name = File(path).name
            if (path !in expected || path != photoPath(name)) continue
            File(incomingDir, name).writeBytes(crypto.encrypt(zip.readBytes()))
        }
        // The archive ends before the file does: only the last piece proves that nothing is missing.
        val rest = ByteArray(DEFAULT_BUFFER_SIZE)
        while (content.read(rest) >= 0) Unit
        return backup
    }

    private fun InputStream.readPrefix(): ByteArray {
        val prefix = ByteArray(BackupCrypto.MAGIC_SIZE)
        var read = 0
        while (read < prefix.size) {
            val n = read(prefix, read, prefix.size - read)
            if (n < 0) break
            read += n
        }
        return prefix.copyOf(read)
    }

    private companion object {
        const val JOURNAL_ENTRY = "journal.json"
    }
}
