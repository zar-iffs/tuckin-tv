package my.tuckin.tv.logic

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinTest {

    @Test
    fun rightPinVerifiesWrongPinDoesNot() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("2468", salt)
        assertTrue(PinHasher.verify("2468", salt, hash))
        assertFalse(PinHasher.verify("2469", salt, hash))
        assertFalse(PinHasher.verify("246", salt, hash))
    }

    @Test
    fun sameSaltSamePinGivesSameHash() {
        val salt = PinHasher.newSalt()
        assertArrayEquals(PinHasher.hash("1357", salt), PinHasher.hash("1357", salt))
    }

    @Test
    fun differentSaltsGiveDifferentHashes() {
        val a = PinHasher.hash("1357", PinHasher.newSalt())
        val b = PinHasher.hash("1357", PinHasher.newSalt())
        assertNotEquals(PinHasher.encode(a), PinHasher.encode(b))
    }

    @Test
    fun storedFormRoundTrips() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("9021", salt)
        val back = PinHasher.decode(PinHasher.encode(hash))
        assertTrue(PinHasher.verify("9021", PinHasher.decode(PinHasher.encode(salt)), back))
    }

    @Test
    fun pinValidity() {
        assertTrue(PinPolicy.isValid("1234"))
        assertTrue(PinPolicy.isValid("12345678"))
        assertFalse(PinPolicy.isValid("123"))
        assertFalse(PinPolicy.isValid("123456789"))
        assertFalse(PinPolicy.isValid("12a4"))
        assertFalse(PinPolicy.isValid(""))
    }

    @Test
    fun lockoutGrowsThenCaps() {
        for (f in 0..4) assertEquals(0L, PinPolicy.lockoutSeconds(f))
        assertEquals(300L, PinPolicy.lockoutSeconds(5))
        assertEquals(600L, PinPolicy.lockoutSeconds(6))
        assertEquals(1200L, PinPolicy.lockoutSeconds(7))
        assertEquals(2400L, PinPolicy.lockoutSeconds(8))
        assertEquals(3600L, PinPolicy.lockoutSeconds(9))
        assertEquals(3600L, PinPolicy.lockoutSeconds(50))
    }
}
