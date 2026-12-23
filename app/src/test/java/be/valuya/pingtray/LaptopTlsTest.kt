package be.valuya.pingtray

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test
import java.util.Base64

class LaptopTlsTest {
    private val some = "ab".repeat(32)

    @Test
    fun neverWithoutEncryption() {
        assertNull(LaptopTls.of("host:18765/pub", null))
        assertNull(LaptopTls.of("host:18765/pub", "abcd"))
        assertEquals("https://host:18765/pub", LaptopTls.of("host:18765/pub", some)?.url.toString())
        // a certificate checked as on the web needs no fingerprint
        assertNotNull(LaptopTls.of("https://host:18765/pub", null))
    }

    @Test
    fun readsFingerprints() {
        assertEquals(some, parseFingerprint(" ${some.uppercase()} "))
        assertNull(parseFingerprint("$some:"))
        assertNull(parseFingerprint(null))
    }

    /** Against a real pingtray: PINGTRAY_TEST="host:port/pub token fingerprint". */
    @Test
    fun talksToPingtray() {
        val live = System.getenv("PINGTRAY_TEST")
        assumeNotNull(live)
        val (address, token, fingerprint) = live!!.split(' ')
        fun post(to: LaptopTls, password: String) = runCatching {
            val auth = Base64.getEncoder().encodeToString("pingtray:$password".toByteArray())
            val body = """[{"_type":"location","tst":1791792000,"lat":50.56,"lon":4.69}]"""
            to.client.newCall(Request.Builder().url(to.url).header("Authorization", "Basic $auth").post(body.toRequestBody()).build())
                .execute().use { it.code }
        }
        val laptop = LaptopTls.of(address, fingerprint)!!
        assertEquals(200, post(laptop, token).getOrThrow())
        assertEquals(401, post(laptop, "wrong").getOrThrow())
        val stranger = post(LaptopTls.of(address, some)!!, token)
        assertTrue("$stranger", LaptopTls.isStranger(stranger.exceptionOrNull()))
    }
}
