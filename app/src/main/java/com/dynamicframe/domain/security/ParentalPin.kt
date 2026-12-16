package com.dynamicframe.domain.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PIN de salón: 4 dígitos guardados como `v1:<sal>:<sha256(sal+pin)>`, nunca en claro.
 * Un PIN de 4 cifras no resiste un ataque offline; el hash solo evita leerlo de un vistazo
 * en una copia de los datos. La protección real es el límite de intentos ([PinAttemptLimiter]).
 */
object PinCodec {
    const val PIN_LENGTH = 4
    private const val VERSION = "v1"

    fun isValid(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    fun encode(pin: String, salt: ByteArray = randomSalt()): String {
        require(isValid(pin)) { "El PIN debe tener $PIN_LENGTH dígitos" }
        return "$VERSION:${salt.toHex()}:${digest(salt, pin).toHex()}"
    }

    fun verify(pin: String, encoded: String): Boolean {
        if (!isValid(pin)) return false
        val parts = encoded.split(':')
        if (parts.size != 3 || parts[0] != VERSION) return false
        val salt = parts[1].hexToBytes() ?: return false
        val expected = parts[2].hexToBytes() ?: return false
        return MessageDigest.isEqual(digest(salt, pin), expected)
    }

    fun isSet(encoded: String): Boolean = encoded.startsWith("$VERSION:")

    private fun randomSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    private fun digest(salt: ByteArray, pin: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(salt + pin.toByteArray(Charsets.UTF_8))

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0) return null
        return runCatching { chunked(2).map { it.toInt(16).toByte() }.toByteArray() }.getOrNull()
    }
}

/** Tras [maxAttempts] fallos seguidos bloquea durante [lockoutMillis] (crece al repetirse). */
class PinAttemptLimiter(
    private val maxAttempts: Int = 5,
    private val lockoutMillis: Long = 30_000L,
) {
    private var failures = 0
    private var lockouts = 0
    private var lockedUntil = 0L

    /** Milisegundos de espera restantes; 0 si se puede intentar. */
    fun remainingLockMillis(nowMillis: Long): Long = (lockedUntil - nowMillis).coerceAtLeast(0L)

    fun registerFailure(nowMillis: Long) {
        failures++
        if (failures >= maxAttempts) {
            lockouts++
            failures = 0
            lockedUntil = nowMillis + lockoutMillis * lockouts.coerceAtMost(10)
        }
    }

    fun registerSuccess() {
        failures = 0
        lockouts = 0
        lockedUntil = 0L
    }
}

/** Resultado de comprobar un PIN escrito. */
sealed interface PinCheckResult {
    data object Ok : PinCheckResult
    data class Wrong(val lockedForMillis: Long) : PinCheckResult
    data class Locked(val lockedForMillis: Long) : PinCheckResult
}

/**
 * Estado de la sesión: tras acertar el PIN, ajustes y borrado quedan abiertos [unlockWindowMillis]
 * para no pedirlo en cada pantalla. Vive mientras la app esté en memoria.
 */
@Singleton
class ParentalLockSession @Inject constructor() {
    private val limiter = PinAttemptLimiter()
    private var unlockedUntil = 0L
    var unlockWindowMillis: Long = 10 * 60_000L

    fun isUnlocked(pinEncoded: String, nowMillis: Long): Boolean =
        !PinCodec.isSet(pinEncoded) || nowMillis < unlockedUntil

    fun check(pin: String, pinEncoded: String, nowMillis: Long): PinCheckResult {
        val wait = limiter.remainingLockMillis(nowMillis)
        if (wait > 0L) return PinCheckResult.Locked(wait)
        return if (PinCodec.verify(pin, pinEncoded)) {
            limiter.registerSuccess()
            unlockedUntil = nowMillis + unlockWindowMillis
            PinCheckResult.Ok
        } else {
            limiter.registerFailure(nowMillis)
            PinCheckResult.Wrong(limiter.remainingLockMillis(nowMillis))
        }
    }

    /** Al crear o cambiar el PIN quien lo escribe ya demostró conocerlo. */
    fun unlockAfterChange(nowMillis: Long) {
        unlockedUntil = nowMillis + unlockWindowMillis
    }

    fun lock() {
        unlockedUntil = 0L
    }
}
