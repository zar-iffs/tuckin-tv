package my.tuckin.tv.logic

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** A PIN is stored only as a salted PBKDF2 hash. */
object PinHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun verify(pin: String, salt: ByteArray, expected: ByteArray): Boolean =
        MessageDigest.isEqual(hash(pin, salt), expected)

    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)
}

object PinPolicy {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8
    const val FREE_ATTEMPTS = 5

    fun isValid(pin: String): Boolean =
        pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

    /**
     * Lock-out after [failures] wrong PINs in a row: none for the first 4,
     * then 5, 10, 20, 40 minutes, and 60 minutes from then on.
     */
    fun lockoutSeconds(failures: Int): Long {
        if (failures < FREE_ATTEMPTS) return 0
        val step = (failures - FREE_ATTEMPTS).coerceAtMost(4)
        return minOf(3600L, 300L * (1L shl step))
    }
}
