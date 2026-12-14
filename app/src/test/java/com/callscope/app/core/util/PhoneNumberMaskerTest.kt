package com.callscope.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneNumberMaskerTest {

    @Test
    fun `null or blank or special presentation codes mask as Unknown or Withheld`() {
        assertEquals("Unknown / Withheld", PhoneNumberMasker.mask(null))
        assertEquals("Unknown / Withheld", PhoneNumberMasker.mask(""))
        assertEquals("Unknown / Withheld", PhoneNumberMasker.mask("   "))
        assertEquals("Unknown / Withheld", PhoneNumberMasker.mask("-1"))
        assertEquals("Unknown / Withheld", PhoneNumberMasker.mask("-2"))
        assertEquals("Unknown / Withheld", PhoneNumberMasker.mask("-3"))
        assertEquals("Unknown / Withheld", PhoneNumberMasker.mask("Private"))
    }

    @Test
    fun `short codes mask cleanly without exposing full number`() {
        assertEquals("••", PhoneNumberMasker.mask("99"))
        assertEquals("•••1", PhoneNumberMasker.mask("9111"))
        assertEquals("••••56", PhoneNumberMasker.mask("123456"))
    }

    @Test
    fun `standard and international numbers keep prefix sign and last four digits only`() {
        assertEquals("••••••7890", PhoneNumberMasker.mask("0501237890"))
        assertEquals("+•••••••7890", PhoneNumberMasker.mask("+1-415-555-7890"))
    }
}
