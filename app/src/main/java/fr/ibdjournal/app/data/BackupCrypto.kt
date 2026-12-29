package fr.ibdjournal.app.data

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-based backup encryption (javax.crypto only, no Android dependency).
 *
 * File format, in order:
 * - `IBDJENC1` (8 ASCII bytes): signature;
 * - PBKDF2 iteration count (32-bit big-endian int): read from the file, so it can be changed later;
 * - random salt (16 bytes);
 * - random IV (12 bytes);
 * - AES-256-GCM ciphertext followed by the authentication tag (128 bits).
 *
 * That format has to be held in memory as a whole. Backups with photos, too large for this, use
 * `IBDJENC2`: same header without the IV, then pieces of [CHUNK_BYTES] (the last one may be
 * shorter), each encrypted and followed by its own tag. The IV of a piece is its number and
 * whether it is the last one: a missing, moved or cut piece is detected. The key is only used for
 * one file, thanks to the salt, so no IV is used twice with it.
 *
 * Key: PBKDF2WithHmacSHA256(password, salt, iterations) → 256 bits.
 * The whole header serves as associated data (AAD): any modification is detected on decryption.
 * Forgotten password = unrecoverable file: no backdoor.
 */
object BackupCrypto {
    const val ITERATIONS = 600_000

    internal const val CHUNK_BYTES = 1 shl 20

    private val MAGIC = "IBDJENC1".toByteArray(Charsets.US_ASCII)
    private val CHUNKED_MAGIC = "IBDJENC2".toByteArray(Charsets.US_ASCII)
    val MAGIC_SIZE = MAGIC.size
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    /** Upper bound against a hostile header: avoids an endless key derivation. */
    private const val MAX_ITERATIONS = 10_000_000

    private val random = SecureRandom()

    /** Wrong password or tampered file: GCM cannot tell the two apart. */
    class WrongPasswordException : Exception("Wrong password or damaged file")

    /** Missing or inconsistent header: this is not a readable encrypted backup. */
    class InvalidBackupException(message: String) : IOException(message)

    /** True if [prefix] starts with the signature of an encrypted backup, with or without photos. */
    fun hasMagic(prefix: ByteArray): Boolean = prefix.startsWith(MAGIC) || isChunked(prefix)

    /** True if [prefix] starts with the signature of a backup to read with [decryptChunked]. */
    fun isChunked(prefix: ByteArray): Boolean = prefix.startsWith(CHUNKED_MAGIC)

    private fun ByteArray.startsWith(magic: ByteArray): Boolean =
        size >= magic.size && copyOf(magic.size).contentEquals(magic)

    /**
     * Writes the header to [output] then returns a stream that encrypts what is written to it.
     * Closing the returned stream writes the GCM tag and closes [output].
     */
    fun encrypt(output: OutputStream, password: CharArray, iterations: Int = ITERATIONS): OutputStream {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = header(MAGIC, iterations, salt, iv)
        val cipher = cipher(Cipher.ENCRYPT_MODE, key(password, iterations, salt), iv, header)
        output.write(header)
        return CipherOutputStream(output, cipher)
    }

    /**
     * Reads a complete encrypted backup and returns the plaintext, verified by GCM.
     * @throws WrongPasswordException wrong password or modified/truncated file
     * @throws InvalidBackupException missing or invalid header
     */
    fun decrypt(input: InputStream, password: CharArray): ByteArray {
        val data = DataInputStream(input)
        try {
            val iterations = data.readIterations(MAGIC)
            val salt = ByteArray(SALT_BYTES).also(data::readFully)
            val iv = ByteArray(IV_BYTES).also(data::readFully)
            val header = header(MAGIC, iterations, salt, iv)
            val cipher = cipher(Cipher.DECRYPT_MODE, key(password, iterations, salt), iv, header)
            // GCM only releases the plaintext after verifying the tag: reading it fully is mandatory.
            return cipher.doFinal(data.readBytes())
        } catch (e: EOFException) {
            throw InvalidBackupException("Truncated header")
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    /**
     * Same as [encrypt] for content of any size, encrypted piece by piece. Only closing the
     * returned stream writes the last piece: after an error, leave it open and the file stays
     * recognizable as incomplete.
     */
    fun encryptChunked(output: OutputStream, password: CharArray, iterations: Int = ITERATIONS): OutputStream {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val header = header(CHUNKED_MAGIC, iterations, salt)
        val key = key(password, iterations, salt)
        output.write(header)
        return ChunkedOutput(output, key, header)
    }

    /**
     * Decrypts what [encryptChunked] wrote, as it is read. Each piece is verified before being
     * returned, but only reaching the end proves that the file is complete.
     * Reading throws [WrongPasswordException] on a wrong password or a modified/truncated file.
     * @throws InvalidBackupException missing or invalid header
     */
    fun decryptChunked(input: InputStream, password: CharArray): InputStream {
        val data = DataInputStream(input)
        try {
            val iterations = data.readIterations(CHUNKED_MAGIC)
            val salt = ByteArray(SALT_BYTES).also(data::readFully)
            return ChunkedInput(input, key(password, iterations, salt), header(CHUNKED_MAGIC, iterations, salt))
        } catch (e: EOFException) {
            throw InvalidBackupException("Truncated header")
        }
    }

    private fun DataInputStream.readIterations(expectedMagic: ByteArray): Int {
        val magic = ByteArray(expectedMagic.size).also(::readFully)
        if (!magic.contentEquals(expectedMagic)) throw InvalidBackupException("Not an encrypted backup")
        val iterations = readInt()
        if (iterations !in 1..MAX_ITERATIONS) throw InvalidBackupException("Invalid iteration count")
        return iterations
    }

    private fun header(magic: ByteArray, iterations: Int, vararg parts: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            write(magic)
            writeInt(iterations)
            parts.forEach(::write)
        }
        return bytes.toByteArray()
    }

    private fun key(password: CharArray, iterations: Int, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            SecretKeySpec(keyBytes, "AES")
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun cipher(mode: Int, key: SecretKeySpec, iv: ByteArray, header: ByteArray): Cipher =
        Cipher.getInstance(TRANSFORMATION).apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header)
        }

    private fun chunkIv(index: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(IV_BYTES).putInt(index).put(if (last) 1 else 0).array()

    private class ChunkedOutput(
        private val output: OutputStream,
        private val key: SecretKeySpec,
        private val header: ByteArray,
    ) : OutputStream() {
        private val chunk = ByteArray(CHUNK_BYTES)
        private var filled = 0
        private var index = 0
        private var closed = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()))

        override fun write(b: ByteArray, off: Int, len: Int) {
            var from = off
            val end = off + len
            while (from < end) {
                // Written once more data arrives: the last piece has to be known as such.
                if (filled == chunk.size) writeChunk(last = false)
                val count = minOf(end - from, chunk.size - filled)
                b.copyInto(chunk, filled, from, from + count)
                filled += count
                from += count
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            writeChunk(last = true)
            output.close()
        }

        private fun writeChunk(last: Boolean) {
            output.write(cipher(Cipher.ENCRYPT_MODE, key, chunkIv(index++, last), header).doFinal(chunk, 0, filled))
            filled = 0
        }
    }

    private class ChunkedInput(
        private val input: InputStream,
        private val key: SecretKeySpec,
        private val header: ByteArray,
    ) : InputStream() {
        /** Read ahead: a piece is the last one when nothing follows it. */
        private var next = readSealed()
        private var chunk = ByteArray(0)
        private var position = 0
        private var index = 0
        private var ended = false

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (position == chunk.size) {
                if (ended) return -1
                openNext()
            }
            val count = minOf(len, chunk.size - position)
            chunk.copyInto(b, off, position, position + count)
            position += count
            return count
        }

        override fun close() = input.close()

        private fun openNext() {
            val sealed = next
            next = readSealed()
            ended = next.isEmpty()
            if (sealed.size < TAG_BYTES) throw WrongPasswordException()
            chunk = try {
                cipher(Cipher.DECRYPT_MODE, key, chunkIv(index++, ended), header).doFinal(sealed)
            } catch (e: AEADBadTagException) {
                throw WrongPasswordException()
            }
            position = 0
        }

        private fun readSealed(): ByteArray {
            val sealed = ByteArray(CHUNK_BYTES + TAG_BYTES)
            var filled = 0
            while (filled < sealed.size) {
                val count = input.read(sealed, filled, sealed.size - filled)
                if (count < 0) return sealed.copyOf(filled)
                filled += count
            }
            return sealed
        }
    }
}
