package fr.ibdjournal.app

import fr.ibdjournal.app.data.BackupCrypto
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Backups with photos, encrypted piece by piece: a damaged file must never pass for a whole one. */
class BackupCryptoTest {
    private val password get() = "correct horse".toCharArray()

    /** Signature, iterations and salt. */
    private val headerSize = 8 + 4 + 16
    private val sealedChunk = BackupCrypto.CHUNK_BYTES + 16

    private fun encrypt(plain: ByteArray): ByteArray = ByteArrayOutputStream().also { output ->
        BackupCrypto.encryptChunked(output, password, iterations = 1).use { it.write(plain) }
    }.toByteArray()

    private fun decrypt(file: ByteArray, password: CharArray = this.password): ByteArray =
        BackupCrypto.decryptChunked(file.inputStream(), password).use { it.readBytes() }

    private fun assertRejected(file: ByteArray) {
        assertThrows(BackupCrypto.WrongPasswordException::class.java) { decrypt(file) }
    }

    @Test
    fun contentOfAnySizeComesBackUnchanged() {
        val chunk = BackupCrypto.CHUNK_BYTES
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, 3 * chunk)) {
            val plain = Random(size).nextBytes(size)
            assertArrayEquals("$size bytes", plain, decrypt(encrypt(plain)))
        }
    }

    @Test
    fun fileCutBetweenTwoPiecesIsRejected() {
        val file = encrypt(ByteArray(3 * BackupCrypto.CHUNK_BYTES))
        assertRejected(file.copyOf(headerSize + 2 * sealedChunk))
        assertRejected(file.copyOf(headerSize + 2 * sealedChunk + 5))
        assertRejected(file.copyOf(headerSize))
    }

    @Test
    fun movedChangedOrAddedPiecesAreRejected() {
        val file = encrypt(Random(1).nextBytes(3 * BackupCrypto.CHUNK_BYTES))
        val header = file.copyOf(headerSize)
        val pieces = (0..2).map { file.copyOfRange(headerSize + it * sealedChunk, headerSize + (it + 1) * sealedChunk) }
        assertRejected(header + pieces[1] + pieces[0] + pieces[2])
        assertRejected(file + pieces[2])
        assertRejected(file.copyOf().also { it[headerSize + sealedChunk + 100]++ })
        // Iteration count and salt.
        assertRejected(file.copyOf().also { it[11]++ })
        assertRejected(file.copyOf().also { it[12]++ })
    }

    @Test
    fun wrongPasswordIsRejected() {
        val file = encrypt(ByteArray(10))
        assertThrows(BackupCrypto.WrongPasswordException::class.java) { decrypt(file, "wrong".toCharArray()) }
    }

    @Test
    fun fileLeftOpenAfterAnErrorIsRejected() {
        val output = ByteArrayOutputStream()
        BackupCrypto.encryptChunked(output, password, iterations = 1).write(ByteArray(2 * BackupCrypto.CHUNK_BYTES + 1))
        assertRejected(output.toByteArray())
    }

    @Test
    fun backupsWithoutPhotosKeepTheirFormat() {
        val output = ByteArrayOutputStream()
        BackupCrypto.encrypt(output, password, iterations = 1).use { it.write(byteArrayOf(1, 2, 3)) }
        val file = output.toByteArray()
        assertTrue(BackupCrypto.hasMagic(file))
        assertFalse(BackupCrypto.isChunked(file))
        assertArrayEquals(byteArrayOf(1, 2, 3), BackupCrypto.decrypt(file.inputStream(), password))
    }
}
