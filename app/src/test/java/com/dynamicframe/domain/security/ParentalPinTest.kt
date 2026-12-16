package com.dynamicframe.domain.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalPinTest {

    @Test
    fun onlyFourDigitsAreValid() {
        assertTrue(PinCodec.isValid("0427"))
        assertFalse(PinCodec.isValid("427"))
        assertFalse(PinCodec.isValid("12a4"))
        assertFalse(PinCodec.isValid("12345"))
    }

    @Test
    fun encodedPinIsNotStoredInClearAndVerifies() {
        val encoded = PinCodec.encode("0427")
        assertFalse(encoded.contains("0427"))
        assertTrue(PinCodec.isSet(encoded))
        assertTrue(PinCodec.verify("0427", encoded))
        assertFalse(PinCodec.verify("0428", encoded))
    }

    @Test
    fun saltMakesEachEncodingDifferent() {
        assertNotEquals(PinCodec.encode("1111"), PinCodec.encode("1111"))
    }

    @Test
    fun corruptOrEmptyValuesNeverVerify() {
        assertFalse(PinCodec.isSet(""))
        assertFalse(PinCodec.verify("1234", ""))
        assertFalse(PinCodec.verify("1234", "v1:zz:yy"))
        assertFalse(PinCodec.verify("1234", "v2:00:00"))
    }

    @Test
    fun sessionWithoutPinIsAlwaysUnlocked() {
        val session = ParentalLockSession()
        assertTrue(session.isUnlocked("", nowMillis = 0L))
    }

    @Test
    fun correctPinUnlocksForTheWindowOnly() {
        val session = ParentalLockSession()
        val encoded = PinCodec.encode("2580")
        assertFalse(session.isUnlocked(encoded, 1_000L))
        assertEquals(PinCheckResult.Ok, session.check("2580", encoded, 1_000L))
        assertTrue(session.isUnlocked(encoded, 1_000L + session.unlockWindowMillis - 1))
        assertFalse(session.isUnlocked(encoded, 1_000L + session.unlockWindowMillis))
        session.check("2580", encoded, 5_000L)
        session.lock()
        assertFalse(session.isUnlocked(encoded, 5_001L))
    }

    @Test
    fun fiveWrongAttemptsLockAndCorrectPinIsRejectedWhileLocked() {
        val session = ParentalLockSession()
        val encoded = PinCodec.encode("2580")
        repeat(4) { assertEquals(PinCheckResult.Wrong(0L), session.check("0000", encoded, 10_000L)) }
        val fifth = session.check("0000", encoded, 10_000L)
        assertEquals(PinCheckResult.Wrong(30_000L), fifth)
        assertEquals(PinCheckResult.Locked(20_000L), session.check("2580", encoded, 20_000L))
        assertEquals(PinCheckResult.Ok, session.check("2580", encoded, 40_000L))
    }

    @Test
    fun repeatedLockoutsGrow() {
        val limiter = PinAttemptLimiter(maxAttempts = 2, lockoutMillis = 1_000L)
        repeat(2) { limiter.registerFailure(0L) }
        assertEquals(1_000L, limiter.remainingLockMillis(0L))
        repeat(2) { limiter.registerFailure(1_000L) }
        assertEquals(2_000L, limiter.remainingLockMillis(1_000L))
        limiter.registerSuccess()
        assertEquals(0L, limiter.remainingLockMillis(1_000L))
    }
}
