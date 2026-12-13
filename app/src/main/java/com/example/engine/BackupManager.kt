package com.example.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

/**
 * Copia de seguridad local real: ZIP con los datos de la app
 * (databases, files, shared_prefs, no_backup y blackbox completos),
 * excluyendo cachés igual que la migración manual verificada:
 * cache/, code_cache/, cualquier carpeta llamada cache, offlineX
 * y app_webview*. Sin dependencias nuevas (java.util.zip).
 */
object BackupManager {

    private val TOP_DIRS = listOf("databases", "files", "shared_prefs", "no_backup", "blackbox")

    // Marcador al inicio y manifiesto al final del ZIP: si la copia se
    // interrumpió (disco lleno, app cerrada), el marcador está pero el
    // manifiesto no, o los totales no cuadran, y restaurar la rechaza
    // en vez de restaurar una copia incompleta sin avisar. Las copias
    // viejas sin marcador se siguen aceptando con la validación anterior.
    private const val MARKER_ENTRY = "panda-clone-backup-v2.txt"
    private const val MANIFEST_ENTRY = "panda-clone-manifest.txt"

    /**
     * Si el proceso murió a mitad del intercambio de una restauración,
     * deja los datos como estaban: las carpetas apartadas en
     * .restore_previous vuelven a su sitio. Si el intercambio sí
     * terminó y solo faltaba limpiar, solo limpia. Sin esto, la app
     * arrancaba vacía y la siguiente restauración borraba la única
     * copia buena. Debe llamarse antes de inicializar el motor.
     */
    fun recoverInterruptedRestore(dataDir: File) {
        val staging = File(dataDir, ".restore_staging")
        val previous = File(dataDir, ".restore_previous")
        if (!previous.exists()) {
            if (staging.exists()) staging.deleteRecursively()
            return
        }
        val swapIncomplete = TOP_DIRS.any { File(staging, it).exists() } ||
            TOP_DIRS.any { !File(dataDir, it).exists() && File(previous, it).exists() }
        if (swapIncomplete) {
            for (top in TOP_DIRS) {
                val aside = File(previous, top)
                if (aside.exists()) {
                    File(dataDir, top).deleteRecursively()
                    aside.renameTo(File(dataDir, top))
                }
            }
        }
        staging.deleteRecursively()
        previous.deleteRecursively()
    }

    private fun isExcluded(file: File): Boolean {
        val name = file.name
        return name == "cache" || name == "code_cache" || name == "offlineX" ||
            name.startsWith("app_webview")
    }

    /** Crea el ZIP en [uri] (SAF). Devuelve bytes escritos. */
    suspend fun createBackup(
        context: Context,
        uri: Uri,
        onProgress: (filesDone: Int, currentName: String) -> Unit,
    ): Long = withContext(Dispatchers.IO) {
        val dataDir = context.dataDir
        val files = mutableListOf<File>()
        for (top in TOP_DIRS) {
            val dir = File(dataDir, top)
            if (dir.exists()) collect(dir, files)
        }
        if (files.isEmpty()) error("No hay datos para respaldar todavía.")

        var written = 0L
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("No se pudo abrir el archivo destino.")
        ZipOutputStream(out.buffered()).use { zip ->
            zip.setLevel(6)
            zip.putNextEntry(ZipEntry(MARKER_ENTRY))
            zip.write("Panda Clone copia de seguridad v2\n".toByteArray())
            zip.closeEntry()
            files.forEachIndexed { index, file ->
                coroutineContext.ensureActive()
                val entryName = file.relativeTo(dataDir).path.replace(File.separatorChar, '/')
                onProgress(index + 1, entryName)
                zip.putNextEntry(ZipEntry(entryName).apply { time = file.lastModified() })
                FileInputStream(file).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        zip.write(buffer, 0, read)
                        written += read
                    }
                }
                zip.closeEntry()
            }
            // Manifiesto final con los totales reales escritos: es la
            // prueba de que la copia llegó hasta el final completa.
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write("files=${files.size}\nbytes=$written\n".toByteArray())
            zip.closeEntry()
        }
        written
    }

    private fun collect(file: File, into: MutableList<File>) {
        if (isExcluded(file)) return
        if (file.isDirectory) {
            file.listFiles()?.forEach { collect(it, into) }
        } else if (file.isFile && file.length() >= 0) {
            into += file
        }
    }

    /** Valida estructura esperada sin extraer nada. */
    suspend fun validateBackup(context: Context, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            var hasDatabases = false
            var hasBlackbox = false
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext false
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.replace('\\', '/')
                    if (name.startsWith("databases/")) hasDatabases = true
                    if (name.startsWith("blackbox/")) hasBlackbox = true
                    if (hasDatabases && hasBlackbox) return@withContext true
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            hasDatabases || hasBlackbox
        }

    /**
     * Restaura el ZIP de forma segura: primero extrae y verifica
     * (descompresión completa, CRC incluido) en una carpeta temporal
     * SIN tocar los datos actuales; solo cuando la copia demostró
     * estar íntegra intercambia las carpetas, guardando las actuales
     * hasta terminar para poder revertir si el intercambio falla.
     * Si algo sale mal antes del intercambio, los datos actuales
     * quedan intactos. El llamador debe detener las instancias antes
     * y reiniciar el proceso después.
     */
    suspend fun restoreBackup(
        context: Context,
        uri: Uri,
        onProgress: (filesDone: Int, currentName: String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        if (!validateBackup(context, uri)) {
            error("El archivo no es una copia de seguridad de Panda Clone.")
        }
        val dataDir = context.dataDir
        // Nunca borrar a ciegas: si una restauración anterior quedó a
        // mitad, .restore_previous puede ser la única copia buena.
        recoverInterruptedRestore(dataDir)
        val staging = File(dataDir, ".restore_staging")
        val previous = File(dataDir, ".restore_previous")
        staging.mkdirs()

        var count = 0
        var extractedBytes = 0L
        var markerSeen = false
        var manifestFiles = -1
        var manifestBytes = -1L
        try {
            val canonicalStaging = staging.canonicalPath
            val input = context.contentResolver.openInputStream(uri)
                ?: error("No se pudo abrir la copia de seguridad.")
            ZipInputStream(input.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    coroutineContext.ensureActive()
                    val name = entry.name.replace('\\', '/')
                    if (name == MARKER_ENTRY) markerSeen = true
                    if (name == MANIFEST_ENTRY) {
                        val text = zip.readBytes().decodeToString()
                        manifestFiles = Regex("files=(\\d+)").find(text)
                            ?.groupValues?.get(1)?.toIntOrNull() ?: -1
                        manifestBytes = Regex("bytes=(\\d+)").find(text)
                            ?.groupValues?.get(1)?.toLongOrNull() ?: -1L
                    }
                    // Solo rutas dentro de los directorios esperados.
                    val top = name.substringBefore('/')
                    if (top in TOP_DIRS && !name.contains("..")) {
                        val target = File(staging, name)
                        // Protección zip-slip: nunca fuera del destino.
                        if (target.canonicalPath.startsWith(canonicalStaging + File.separator)) {
                            if (entry.isDirectory) {
                                target.mkdirs()
                            } else {
                                target.parentFile?.mkdirs()
                                target.outputStream().buffered().use { out ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        val read = zip.read(buffer)
                                        if (read < 0) break
                                        out.write(buffer, 0, read)
                                        extractedBytes += read
                                    }
                                }
                                if (entry.time > 0) target.setLastModified(entry.time)
                                count++
                                onProgress(count, name)
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            if (count == 0) error("La copia no contenía datos restaurables.")
            // Una copia real de Panda Clone siempre trae la base de
            // datos y las instancias (blackbox); si falta alguna, el
            // ZIP está incompleto/truncado y no se toca nada.
            val hasDatabases = File(staging, "databases").walkTopDown().any { it.isFile }
            val hasBlackbox = File(staging, "blackbox").walkTopDown().any { it.isFile }
            if (!hasDatabases || !hasBlackbox) {
                error("La copia está incompleta (faltan datos de instancias). No se tocó nada.")
            }
            // Copia v2: el manifiesto final debe existir y cuadrar
            // exacto; si no, la copia se interrumpió al crearla y
            // restaurarla dejaría instancias a medias sin avisar.
            if (markerSeen && (manifestFiles != count || manifestBytes != extractedBytes)) {
                error("La copia está incompleta o dañada (no cuadra con su manifiesto). No se tocó nada.")
            }
        } catch (e: Exception) {
            // La copia falló: los datos actuales no se tocaron.
            staging.deleteRecursively()
            throw e
        }

        // La copia está íntegra: intercambio con red de seguridad.
        // Las carpetas actuales se apartan (no se borran) hasta que
        // las restauradas estén en su sitio.
        previous.mkdirs()
        val movedAside = mutableListOf<String>()
        val movedIn = mutableListOf<String>()
        try {
            for (top in TOP_DIRS) {
                val current = File(dataDir, top)
                if (current.exists()) {
                    check(current.renameTo(File(previous, top))) {
                        "No se pudo apartar $top para restaurar."
                    }
                    movedAside += top
                }
            }
            for (top in TOP_DIRS) {
                val restored = File(staging, top)
                if (restored.exists()) {
                    check(restored.renameTo(File(dataDir, top))) {
                        "No se pudo colocar $top restaurado."
                    }
                    movedIn += top
                }
            }
        } catch (e: Exception) {
            // Revertir: fuera lo restaurado a medias, de vuelta lo actual.
            for (top in movedIn) File(dataDir, top).deleteRecursively()
            for (top in movedAside) {
                File(previous, top).renameTo(File(dataDir, top))
            }
            staging.deleteRecursively()
            previous.deleteRecursively()
            throw e
        }
        staging.deleteRecursively()
        previous.deleteRecursively()
        count
    }
}
