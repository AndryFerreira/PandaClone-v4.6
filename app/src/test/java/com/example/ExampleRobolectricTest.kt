package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.PandaClonePreferences
import com.example.data.PandaCloneRepository
import com.example.data.local.CloneInstanceEntity
import com.example.data.local.CloneNotificationEntity
import com.example.data.local.PandaCloneDatabase
import com.example.engine.InstalledAppScanner
import com.example.engine.NormalProfileCloneEngine
import com.example.engine.StorageInspector
import com.example.engine.VerificationEngine
import com.example.engine.apk.ApkSignerV2
import com.example.engine.apk.AxmlRewriter
import com.example.engine.apk.LocalSigningKeyManager
import com.example.model.CloneIconStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Panda Clone`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Panda Clone", context.getString(R.string.app_name))
    }

    @Test
    fun `normal profile clone engine builds unique slot package names`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = NormalProfileCloneEngine(context)

        val c1 = engine.buildClonedPackageName("com.example.muse", 1)
        val c2 = engine.buildClonedPackageName("com.example.muse", 2)
        val c3 = engine.buildClonedPackageName("com.example.muse", 3)

        assertEquals("panda.c1.com_example_muse", c1)
        assertEquals("panda.c2.com_example_muse", c2)
        assertEquals("panda.c3.com_example_muse", c3)
    }

    @Test
    fun `apk signer v2 produces valid signed apk with apk sig block 42 magic`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val keyManager = LocalSigningKeyManager(context)
        val identity = keyManager.getOrCreateIdentity()

        val srcApk = File(context.cacheDir, "test_src.apk")
        val outApk = File(context.cacheDir, "test_signed_v2.apk")

        ZipOutputStream(FileOutputStream(srcApk)).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            // Minimal ResXML header + empty string pool just for ZIP/signing structural test
            val fakeAxml = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN).apply {
                putShort(0x0003) // RES_XML_TYPE
                putShort(8)
                putInt(36)
                putShort(0x0001) // RES_STRING_POOL_TYPE
                putShort(28)
                putInt(28)
                putInt(0) // stringCount
                putInt(0) // styleCount
                putInt(0x0100) // UTF8
                putInt(28)
                putInt(0)
            }.array()
            zos.write(fakeAxml)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("classes.dex"))
            zos.write("dex\n039\u0000".toByteArray())
            zos.closeEntry()
        }

        ApkSignerV2.rebuildAndSignApk(
            sourceApk = srcApk,
            outputApk = outApk,
            privateKey = identity.privateKey,
            certificate = identity.certificate,
        ) { raw ->
            AxmlRewriter.rewriteManifest(
                axmlBytes = raw,
                originalPackage = "com.test.app",
                clonedPackage = "panda.c1.com_test_app",
                customAppLabel = "Test1",
                cloneSlotTag = "c1",
            )
        }

        assertTrue(outApk.exists())
        val bytes = outApk.readBytes()
        val magicIndex = String(bytes, Charsets.US_ASCII).indexOf("APK Sig Block 42")
        assertTrue(magicIndex > 0)
        ZipFile(outApk).use { zf ->
            assertNotNull(zf.getEntry("AndroidManifest.xml"))
            assertNotNull(zf.getEntry("classes.dex"))
        }
    }

    @Test
    fun `room persistence manages multiple clones of same source app and notifications`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = PandaCloneDatabase.getInstance(context).pandaCloneDao()
        val now = System.currentTimeMillis()

        dao.upsertClone(
            CloneInstanceEntity(
                id = "panda.c1.com_muse",
                slotNumber = 1,
                sourcePackageName = "com.muse",
                clonedPackageName = "panda.c1.com_muse",
                originalAppName = "Muse",
                customName = "Muse1",
                badgeColorHex = 0xFF22D3EE,
                iconStyle = CloneIconStyle.GRADIENT_RING.name,
                customIconPath = null,
                isInstalled = true,
                launchCount = 0,
                lastLaunchedAt = null,
                createdAt = now,
                notificationsEnabled = true,
                mirrorNotifications = true,
            )
        )
        dao.upsertClone(
            CloneInstanceEntity(
                id = "panda.c2.com_muse",
                slotNumber = 2,
                sourcePackageName = "com.muse",
                clonedPackageName = "panda.c2.com_muse",
                originalAppName = "Muse",
                customName = "Muse2",
                badgeColorHex = 0xFFF59E0B,
                iconStyle = CloneIconStyle.GRADIENT_RING.name,
                customIconPath = null,
                isInstalled = true,
                launchCount = 0,
                lastLaunchedAt = null,
                createdAt = now + 1,
                notificationsEnabled = true,
                mirrorNotifications = true,
            )
        )

        dao.insertNotification(
            CloneNotificationEntity(
                cloneId = "panda.c2.com_muse",
                clonedPackageName = "panda.c2.com_muse",
                cloneName = "Muse2",
                badgeColorHex = 0xFFF59E0B,
                title = "Mensaje",
                body = "Hola desde Muse2",
                postedAt = now,
                isActive = true,
                sbnKey = "sbn_muse2_1",
            )
        )

        assertEquals(2, dao.getMaxSlotForSource("com.muse"))
        val notifs = dao.observeRecentNotifications().first()
        assertEquals(1, notifs.size)
        assertEquals("panda.c2.com_muse", notifs.first().clonedPackageName)

        dao.deleteNotificationsForClone("panda.c1.com_muse")
        dao.deleteCloneById("panda.c1.com_muse")
        assertNull(dao.getCloneById("panda.c1.com_muse"))
        assertNotNull(dao.getCloneById("panda.c2.com_muse"))
    }

    @Test
    fun `verification suite validates normal profile components`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = PandaCloneDatabase.getInstance(context).pandaCloneDao()
        val cloneEngine = NormalProfileCloneEngine(context)
        val scanner = InstalledAppScanner(context)
        val storage = StorageInspector(context)
        val verifier = VerificationEngine(context, cloneEngine, scanner, storage, dao)
        val repo = PandaCloneRepository(
            context = context,
            dao = dao,
            cloneEngine = cloneEngine,
            appScanner = scanner,
            storageInspector = storage,
            verificationEngine = verifier,
            preferences = PandaClonePreferences(context),
        )

        val checks = repo.runDiagnostics()
        assertEquals(6, checks.size)
    }

    @Test
    fun `real compiled apk can be manifest-rewritten and signed v2`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val candidates = listOf(
            File("build/outputs/apk/debug/app-debug.apk"),
            File("app/build/outputs/apk/debug/app-debug.apk"),
        )
        val realApk = candidates.firstOrNull { it.exists() } ?: return
        val outDir = realApk.parentFile?.parentFile?.parentFile?.parentFile?.let { File(it, "tmp") }
            ?: context.cacheDir
        outDir.mkdirs()
        val clonedApk = File(outDir, "cloned_real_test.apk")

        val identity = LocalSigningKeyManager(context).getOrCreateIdentity()
        ApkSignerV2.rebuildAndSignApk(
            sourceApk = realApk,
            outputApk = clonedApk,
            privateKey = identity.privateKey,
            certificate = identity.certificate,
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
    }
}
