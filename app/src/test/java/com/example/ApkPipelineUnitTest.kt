package com.example

import com.example.engine.apk.ApkSignerV2
import com.example.engine.apk.AxmlRewriter
import com.example.engine.apk.LocalSigningKeyManager
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

class ApkPipelineUnitTest {

    @Test
    fun `real compiled debug apk can be cloned, rewritten and signed v2`() {
        val candidates = listOf(
            File("build/outputs/apk/debug/app-debug.apk"),
            File("app/build/outputs/apk/debug/app-debug.apk"),
        )
        val realApk = candidates.firstOrNull { it.exists() } ?: return
        val outDir = realApk.parentFile?.parentFile?.parentFile?.parentFile?.let { File(it, "tmp") }
            ?: File("build/tmp")
        outDir.mkdirs()
        val clonedApk = File(outDir, "cloned_real_test.apk")

        val keyPair = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048, SecureRandom())
        }.generateKeyPair()
        val certDer = LocalSigningKeyManager.buildSelfSignedX509CertDer(keyPair)
        val cert = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate

        ApkSignerV2.rebuildAndSignApk(
            sourceApk = realApk,
            outputApk = clonedApk,
            privateKey = keyPair.private,
            certificate = cert,
        ) { raw ->
            AxmlRewriter.rewriteManifest(
                axmlBytes = raw,
                originalPackage = "com.example",
                clonedPackage = "panda.c1.com_example",
                customAppLabel = "Panda1",
                cloneSlotTag = "c1",
            )
        }

        assertTrue(clonedApk.exists())
        assertTrue(clonedApk.length() > 1024L)
        ZipFile(clonedApk).use { zf ->
            val manifestBytes = zf.getInputStream(zf.getEntry("AndroidManifest.xml")).readBytes()
            val utf8Text = String(manifestBytes, Charsets.UTF_8)
            val utf16Text = String(manifestBytes, Charsets.UTF_16LE)
            assertTrue(
                utf8Text.contains("panda.c1.com_example") ||
                    utf16Text.contains("panda.c1.com_example")
            )
        }
    }
}
