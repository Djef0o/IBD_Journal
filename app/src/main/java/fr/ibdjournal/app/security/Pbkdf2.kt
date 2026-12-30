package fr.ibdjournal.app.security

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.experimental.xor

private const val HMAC = "HmacSHA256"
private const val BLOCK_BYTES = 64

/**
 * AES-256 key from a PIN or a [password], which must not be empty: PBKDF2 with HMAC-SHA256
 * (RFC 8018), reduced to the single block that 256 bits take.
 *
 * Gives the same key as Android's `PBKDF2WithHmacSHA256`, which takes more than twice as long for
 * the same [iterations], most of it in calls between its layers; repeating Android's `Mac` is even
 * slower on some versions. So the rounds, which always hash 32 bytes, are computed here.
 * The iterations protect against guessing, whatever the speed here: someone guessing would use
 * their own implementation.
 */
internal fun pbkdf2Key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
    val encoded = Charsets.UTF_8.encode(CharBuffer.wrap(password))
    val passwordBytes = ByteArray(encoded.remaining()).also(encoded::get)
    encoded.array().fill(0)

    // The first round also hashes the salt, of any length.
    val mac = Mac.getInstance(HMAC).apply { init(SecretKeySpec(passwordBytes, HMAC)) }
    mac.update(salt)
    val first = mac.doFinal(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(1).array())

    // HMAC: hash of the message after one block, then hash of the result after another block.
    val short = if (passwordBytes.size > BLOCK_BYTES) MessageDigest.getInstance("SHA-256").digest(passwordBytes) else passwordBytes
    val block = short.copyOf(BLOCK_BYTES)
    val words = IntArray(ROUND_CONSTANTS.size)
    val inner = stateAfter(block, 0x36, words)
    val outer = stateAfter(block, 0x5c, words)

    val round = IntArray(8).also { ByteBuffer.wrap(first).asIntBuffer().get(it) }
    val result = round.copyOf()
    val state = IntArray(8)
    repeat(iterations - 1) {
        hashAfterBlock(inner, round, state, words)
        hashAfterBlock(outer, round, state, words)
        for (i in result.indices) result[i] = result[i] xor round[i]
    }

    val key = ByteBuffer.allocate(first.size).apply { asIntBuffer().put(result) }.array()
    return try {
        SecretKeySpec(key, "AES")
    } finally {
        listOf(passwordBytes, short, block, first, key).forEach { it.fill(0) }
        listOf(words, inner, outer, round, result, state).forEach { it.fill(0) }
    }
}

/** SHA-256 state once [block], combined with [pad], is hashed. */
private fun stateAfter(block: ByteArray, pad: Byte, words: IntArray): IntArray {
    val padded = ByteArray(BLOCK_BYTES) { block[it] xor pad }
    ByteBuffer.wrap(padded).asIntBuffer().get(words, 0, BLOCK_BYTES / Int.SIZE_BYTES)
    padded.fill(0)
    return INITIAL_STATE.copyOf().also { compress(it, words) }
}

/** Replaces the 32 bytes of [message] by their SHA-256 hash, coming after the block that led to [start]. */
private fun hashAfterBlock(start: IntArray, message: IntArray, state: IntArray, words: IntArray) {
    message.copyInto(words)
    // End of the message, then its length in bits, block included.
    words[8] = 1 shl 31
    words.fill(0, 9, 15)
    words[15] = (BLOCK_BYTES + 32) * Byte.SIZE_BITS
    start.copyInto(state)
    compress(state, words)
    state.copyInto(message)
}

/** SHA-256 compression function (FIPS 180-4) of the 16 first [words]; the others are overwritten. */
private fun compress(state: IntArray, words: IntArray) {
    val constants = ROUND_CONSTANTS
    for (t in 16 until 64) {
        val x = words[t - 15]
        val y = words[t - 2]
        words[t] = words[t - 16] + words[t - 7] +
            (x.rotateRight(7) xor x.rotateRight(18) xor (x ushr 3)) +
            (y.rotateRight(17) xor y.rotateRight(19) xor (y ushr 10))
    }
    var a = state[0]
    var b = state[1]
    var c = state[2]
    var d = state[3]
    var e = state[4]
    var f = state[5]
    var g = state[6]
    var h = state[7]
    for (t in 0 until 64) {
        val t1 = h + (e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)) +
            ((e and f) xor (e.inv() and g)) + constants[t] + words[t]
        val t2 = (a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)) +
            ((a and b) xor (a and c) xor (b and c))
        h = g
        g = f
        f = e
        e = d + t1
        d = c
        c = b
        b = a
        a = t1 + t2
    }
    state[0] += a
    state[1] += b
    state[2] += c
    state[3] += d
    state[4] += e
    state[5] += f
    state[6] += g
    state[7] += h
}

private val INITIAL_STATE = ints(
    0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19,
)

private val ROUND_CONSTANTS = ints(
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
)

private fun ints(vararg values: Long) = IntArray(values.size) { values[it].toInt() }
