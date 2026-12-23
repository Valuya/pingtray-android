package be.valuya.pingtray

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.X509TrustManager

/** SHA-256 of a certificate, as hex. */
fun fingerprint(certificate: X509Certificate): String =
    MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString("") { "%02x".format(it) }

/** A fingerprint as the QR code gives it, or null when it is not one. */
fun parseFingerprint(text: String?): String? =
    text?.trim()?.lowercase()?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }

/** Accepts one certificate: the computer's own, whose fingerprint came with the QR code. */
private class OnlyThisCertificate(private val expected: String) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val certificate = chain?.firstOrNull() ?: throw CertificateException("no certificate")
        if (fingerprint(certificate) != expected) throw CertificateException("not the computer of the QR code")
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
        throw CertificateException("this is not a server")

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/**
 * How to reach the computer: always over TLS. An address typed with
 * "https://" has a certificate of its own, checked as on the web (a reverse
 * proxy); any other needs the fingerprint of the QR code. There is no
 * fallback to an unencrypted connection.
 */
class LaptopTls private constructor(val url: HttpUrl, val client: OkHttpClient) {
    companion object {
        /** Null when the address is not valid, or the fingerprint is missing. */
        fun of(address: String, fingerprint: String?): LaptopTls? {
            val builder = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).followRedirects(false)
            if (address.startsWith("https://")) {
                return address.toHttpUrlOrNull()?.let { LaptopTls(it, builder.build()) }
            }
            val url = "https://$address".toHttpUrlOrNull() ?: return null
            val expected = parseFingerprint(fingerprint) ?: return null
            val trust = OnlyThisCertificate(expected)
            val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
            // the address changes with the network: the certificate says who it is
            val sameCertificate = HostnameVerifier { _, session ->
                (session.peerCertificates.firstOrNull() as? X509Certificate)?.let(::fingerprint) == expected
            }
            return LaptopTls(url, builder.sslSocketFactory(tls.socketFactory, trust).hostnameVerifier(sameCertificate).build())
        }

        /** Whether [error] means that something else answered at the computer's address. */
        fun isStranger(error: Throwable?): Boolean =
            error is SSLException && generateSequence<Throwable>(error) { it.cause }.take(10).any { it is CertificateException }
    }
}
