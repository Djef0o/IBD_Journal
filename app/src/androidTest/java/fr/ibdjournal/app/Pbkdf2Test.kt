package fr.ibdjournal.app

import fr.ibdjournal.app.security.pbkdf2Key
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Test

/** Journals and backups of earlier versions were locked with Android's implementation: a different key would lose them. */
class Pbkdf2Test {
    @Test
    fun givesTheSameKeyAsAndroid() {
        val passwords = listOf(
            "1234",
            "00000000",
            "correct horse battery staple",
            "Crème brûlée à 8 €",
            "пароль 密码 🥐🔑",
            // Exactly a SHA-256 block, then longer: HMAC hashes it first.
            "é".repeat(32),
            "é".repeat(32) + "a",
            "é".repeat(100),
        )
        val salts = listOf(ByteArray(16), ByteArray(16) { (it * 37 - 100).toByte() })
        for (password in passwords) for (salt in salts) for (iterations in listOf(1, 2, 5_000)) {
            val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
            val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            val key = pbkdf2Key(password.toCharArray(), salt, iterations)
            assertArrayEquals("$password, $iterations iterations", expected, key.encoded)
        }
    }
}
