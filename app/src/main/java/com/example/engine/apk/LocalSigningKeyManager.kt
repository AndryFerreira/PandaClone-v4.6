package com.example.engine.apk

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Genera y persiste localmente un par de claves RSA-2048 + certificado X.509 v3 autofirmado
 * usando únicamente APIs estándar de java.security (compatible con Android ART y JVM).
 */
class LocalSigningKeyManager(private val context: Context) {

    data class SigningIdentity(
        val privateKey: PrivateKey,
        val certificate: X509Certificate,
    )

    @Synchronized
    fun getOrCreateIdentity(): SigningIdentity {
        val dir = File(context.filesDir, "signing").apply { mkdirs() }
        val keyFile = File(dir, "panda_signer_pkcs8.der")
        val certFile = File(dir, "panda_signer_cert.der")

        if (keyFile.exists() && certFile.exists()) {
            val loaded = runCatching {
                val keySpec = PKCS8EncodedKeySpec(keyFile.readBytes())
                val privateKey = KeyFactory.getInstance("RSA").generatePrivate(keySpec)
                val cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(certFile.readBytes())) as X509Certificate
                SigningIdentity(privateKey, cert)
            }.getOrNull()
            if (loaded != null) return loaded
        }

        val keyPair = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048, SecureRandom())
        }.generateKeyPair()

        val certDer = buildSelfSignedX509CertDer(keyPair)
        keyFile.writeBytes(keyPair.private.encoded)
        certFile.writeBytes(certDer)

        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate
        return SigningIdentity(keyPair.private, cert)
    }

    companion object {
        // OIDs DER
        private val OID_SHA256_WITH_RSA = byteArrayOf(
            0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B
        )
        private val OID_COMMON_NAME = byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x03)
        private val OID_ORG = byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x0A)
        private val DER_NULL = byteArrayOf(0x05, 0x00)

        fun buildSelfSignedX509CertDer(keyPair: KeyPair): ByteArray {
            val sigAlgId = derSequence(OID_SHA256_WITH_RSA + DER_NULL)
            val serialBytes = ByteArray(8).also { SecureRandom().nextBytes(it) }.apply {
                this[0] = (this[0].toInt() and 0x7F).toByte()
                if (this[0].toInt() == 0) this[0] = 0x01
            }
            val serial = derInteger(BigInteger(1, serialBytes))
            val version = derContextSpecific(0, derInteger(BigInteger.valueOf(2))) // v3

            val name = derSequence(
                derSet(derSequence(OID_COMMON_NAME + derUtf8String("Panda Clone Local Signer"))) +
                    derSet(derSequence(OID_ORG + derUtf8String("Panda Clone")))
            )

            val now = System.currentTimeMillis() - 86_400_000L
            val expiry = now + 365L * 25L * 86_400_000L // 25 años
            val validity = derSequence(derGeneralizedTime(Date(now)) + derGeneralizedTime(Date(expiry)))

            val spki = keyPair.public.encoded
            val tbsCert = derSequence(version + serial + sigAlgId + name + validity + name + spki)

            val signatureBytes = Signature.getInstance("SHA256withRSA").run {
                initSign(keyPair.private)
                update(tbsCert)
                sign()
            }

            return derSequence(tbsCert + sigAlgId + derBitString(signatureBytes))
        }

        private fun derTag(tag: Int, content: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            writeDerLength(out, content.size)
            out.write(content)
            return out.toByteArray()
        }

        private fun writeDerLength(out: ByteArrayOutputStream, len: Int) {
            when {
                len < 128 -> out.write(len)
                len <= 0xFF -> {
                    out.write(0x81)
                    out.write(len)
                }
                len <= 0xFFFF -> {
                    out.write(0x82)
                    out.write((len shr 8) and 0xFF)
                    out.write(len and 0xFF)
                }
                else -> {
                    out.write(0x83)
                    out.write((len shr 16) and 0xFF)
                    out.write((len shr 8) and 0xFF)
                    out.write(len and 0xFF)
                }
            }
        }

        private fun derSequence(content: ByteArray): ByteArray = derTag(0x30, content)
        private fun derSet(content: ByteArray): ByteArray = derTag(0x31, content)
        private fun derContextSpecific(tagNumber: Int, content: ByteArray): ByteArray =
            derTag(0xA0 or tagNumber, content)

        private fun derInteger(value: BigInteger): ByteArray = derTag(0x02, value.toByteArray())

        private fun derUtf8String(text: String): ByteArray =
            derTag(0x0C, text.toByteArray(StandardCharsets.UTF_8))

        private fun derBitString(bytes: ByteArray): ByteArray =
            derTag(0x03, byteArrayOf(0x00) + bytes)

        private fun derGeneralizedTime(date: Date): ByteArray {
            val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return derTag(0x18, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
        }
    }
}
