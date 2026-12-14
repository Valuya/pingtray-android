package be.valuya.pingtray

import org.junit.Assert.assertEquals
import org.junit.Test

class LaptopUrlTest {
    @Test
    fun completesWhatWasTyped() {
        assertEquals("http://pingtray.example.com:18765/pub", completeLaptopUrl("pingtray.example.com"))
        assertEquals("http://pingtray.example.com:18765/pub", completeLaptopUrl(" http://pingtray.example.com "))
        assertEquals("http://host:9000/pub", completeLaptopUrl("host:9000"))
        assertEquals("https://host:18765/x", completeLaptopUrl("https://host/x"))
        assertEquals("http://10.0.0.2:18765/pub", completeLaptopUrl("http://10.0.0.2:18765/pub"))
        assertEquals("http://[fe80::1]:18765/pub", completeLaptopUrl("[fe80::1]"))
        assertEquals("", completeLaptopUrl("  "))
    }
}
