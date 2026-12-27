package com.telafacil.launcher.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneUtilsTest {

    @Test
    fun `matches Brazilian numbers across +55, leading zero, and formatting`() {
        assertTrue(PhoneUtils.numbersMatch("+55 (11) 99999-8888", "11999998888"))
        assertTrue(PhoneUtils.numbersMatch("011 99999-8888", "+5511999998888"))
        assertTrue(PhoneUtils.numbersMatch("99999-8888", "+5511999998888"))
        assertFalse(PhoneUtils.numbersMatch("11999998888", "11988887777"))
        assertFalse(PhoneUtils.numbersMatch("", "11999998888"))
    }

    @Test
    fun `validates phone numbers and rejects placeholders`() {
        assertTrue(PhoneUtils.isValidPhoneNumber("+55 11 99999-8888"))
        assertTrue(PhoneUtils.isValidPhoneNumber("192"))
        assertFalse(PhoneUtils.isValidPhoneNumber("123456"))
        assertFalse(PhoneUtils.isValidPhoneNumber(""))
        assertFalse(PhoneUtils.isValidPhoneNumber("abc1234"))
        assertFalse(PhoneUtils.isValidPhoneNumber("12"))
    }

    @Test
    fun `identifies emergency numbers`() {
        assertTrue(PhoneUtils.isEmergencyNumber("192"))
        assertTrue(PhoneUtils.isEmergencyNumber("190"))
        assertTrue(PhoneUtils.isEmergencyNumber("193"))
        assertFalse(PhoneUtils.isEmergencyNumber("+5511999998888"))
    }
}
