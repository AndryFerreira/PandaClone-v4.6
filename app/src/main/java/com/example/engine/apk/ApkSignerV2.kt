package com.example.engine.apk

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Empaquetador ZIP alineado (4 KB para resources.arsc / 16 KB para librerías nativas .so en Pixel 8 Pro)
 * y firmante APK Signature Scheme v2 en Kotlin puro.
 */
object ApkSignerV2 {

    private const val APK_SIG_BLOCK_MIN_SIZE = 4096
    private const val APK_SIG_SCHEME_V2_BLOCK_ID = 0x7109871a
    private const val SIG_ALG_RSA_PKCS1_V15_SHA256 = 0x0103
    private const val CHUNK_SIZE_BYTES = 1024 * 1024 // 1 MB
    private val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42".toByteArray(StandardCharsets.US_ASCII)

    private data class CentralDirRecord(
        val method: Int,
        val crc: Long,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val dosTime: Int,
        val dosDate: Int,
        val nameBytes: ByteArray,
        val extraBytes: ByteArray,
        val localHeaderOffset: Long,
    )

    fun rebuildAndSignApk(
        sourceApk: File,
        outputApk: File,
        privateKey: PrivateKey,
        certificate: X509Certificate,
        manifestTransformer: (ByteArray) -> ByteArray,
    ) {
        val tempUnsigned = File(outputApk.parentFile, "${outputApk.name}.unsigned.tmp")
        try {
            val cdRecords = mutableListOf<CentralDirRecord>()
            var currentOffset = 0L

            FileOutputStream(tempUnsigned).use { fos ->
                ZipFile(sourceApk).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val name = entry.name
                        if (name.startsWith("META-INF/") &&
                            (name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA") ||
                                name.endsWith(".EC") || name == "META-INF/MANIFEST.MF")
                        ) {
                            continue
                        }

                        val rawBytes = zip.getInputStream(entry).use { it.readBytes() }
                        val payloadUncompressed = if (name == "AndroidManifest.xml") {
                            manifestTransformer(rawBytes)
                        } else {
                            rawBytes
                        }

                        val mustStore = name == "resources.arsc" ||
                            name.endsWith(".so") ||
                            entry.method == ZipEntry.STORED

                        val crc = CRC32().apply { update(payloadUncompressed) }.value
                        val method: Int
                        val compressedBytes: ByteArray
                        if (mustStore) {
                            method = ZipEntry.STORED
                            compressedBytes = payloadUncompressed
                        } else {
                            method = ZipEntry.DEFLATED
                            compressedBytes = deflateRaw(payloadUncompressed)
                        }

                        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
                        val alignment = when {
                            method != ZipEntry.STORED -> 1
                            name.endsWith(".so") -> 16384 // Pixel 8 Pro / Android 15-17 16KB page alignment
                            name == "resources.arsc" -> 4096
                            else -> 4
                        }

                        val baseHeaderLen = 30 + nameBytes.size
                        val extraPadLen = if (alignment > 1) {
                            val rem = ((currentOffset + baseHeaderLen) % alignment).toInt()
                            if (rem == 0) 0 else alignment - rem
                        } else {
                            0
                        }
                        val extraBytes = ByteArray(extraPadLen)

                        val dosTime = 0
                        val dosDate = (2024 - 1980 shl 9) or (1 shl 5) or 1

                        val lfh = ByteBuffer.allocate(30 + nameBytes.size + extraBytes.size)
                            .order(ByteOrder.LITTLE_ENDIAN)
                        lfh.putInt(0x04034b50) // Local file header signature
                        lfh.putShort(20) // version needed
                        lfh.putShort(0x0800) // UTF-8 flag
                        lfh.putShort(method.toShort())
                        lfh.putShort(dosTime.toShort())
                        lfh.putShort(dosDate.toShort())
                        lfh.putInt(crc.toInt())
                        lfh.putInt(compressedBytes.size)
                        lfh.putInt(payloadUncompressed.size)
                        lfh.putShort(nameBytes.size.toShort())
                        lfh.putShort(extraBytes.size.toShort())
                        lfh.put(nameBytes)
                        lfh.put(extraBytes)

                        val lfhBytes = lfh.array()
                        fos.write(lfhBytes)
                        fos.write(compressedBytes)

                        cdRecords.add(
                            CentralDirRecord(
                                method = method,
                                crc = crc,
                                compressedSize = compressedBytes.size.toLong(),
                                uncompressedSize = payloadUncompressed.size.toLong(),
                                dosTime = dosTime,
                                dosDate = dosDate,
                                nameBytes = nameBytes,
                                extraBytes = extraBytes,
                                localHeaderOffset = currentOffset,
                            )
                        )
                        currentOffset += lfhBytes.size + compressedBytes.size
                    }
                }

                val cdOffsetBeforeSigningBlock = currentOffset
                val cdOut = ByteArrayOutputStream()
                cdRecords.forEach { rec ->
                    val cdh = ByteBuffer.allocate(46 + rec.nameBytes.size + rec.extraBytes.size)
                        .order(ByteOrder.LITTLE_ENDIAN)
                    cdh.putInt(0x02014b50) // Central file header signature
                    cdh.putShort(20)
                    cdh.putShort(20)
                    cdh.putShort(0x0800) // UTF-8 flag
                    cdh.putShort(rec.method.toShort())
                    cdh.putShort(rec.dosTime.toShort())
                    cdh.putShort(rec.dosDate.toShort())
                    cdh.putInt(rec.crc.toInt())
                    cdh.putInt(rec.compressedSize.toInt())
                    cdh.putInt(rec.uncompressedSize.toInt())
                    cdh.putShort(rec.nameBytes.size.toShort())
                    cdh.putShort(rec.extraBytes.size.toShort())
                    cdh.putShort(0) // comment length
                    cdh.putShort(0) // disk start
                    cdh.putShort(0) // internal attrs
                    cdh.putInt(0) // external attrs
                    cdh.putInt(rec.localHeaderOffset.toInt())
                    cdh.put(rec.nameBytes)
                    cdh.put(rec.extraBytes)
                    cdOut.write(cdh.array())
                }
                val cdBytes = cdOut.toByteArray()
                fos.write(cdBytes)

                // EoCD temporal con centralDirOffset = cdOffsetBeforeSigningBlock para calcular el digest v2
                val eocdBytes = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putInt(0x06054b50)
                    putShort(0)
                    putShort(0)
                    putShort(cdRecords.size.toShort())
                    putShort(cdRecords.size.toShort())
                    putInt(cdBytes.size)
                    putInt(cdOffsetBeforeSigningBlock.toInt())
                    putShort(0)
                }.array()
                fos.write(eocdBytes)
            }

            // Calcular digest APK Signature Scheme v2 sobre:
            // [0 .. cdOffset) | [cdOffset .. eocdOffset) | [eocd con cdOffset original]
            val totalBeforeSigning = tempUnsigned.length()
            val cdStart = findEocdCentralDirOffset(tempUnsigned)
            val eocdStart = totalBeforeSigning - 22L

            val digest = computeV2ContentDigest(tempUnsigned, cdStart, eocdStart)
            val v2SchemeBlock = buildV2SchemeBlock(digest, privateKey, certificate)
            val apkSigningBlock = buildApkSigningBlock(v2SchemeBlock)

            // Escribir APK final: [ZIP Entries] + [APK Signing Block] + [Central Dir] + [EoCD actualizado]
            RandomAccessFile(tempUnsigned, "r").use { raf ->
                FileOutputStream(outputApk).use { out ->
                    copyRange(raf, out, 0L, cdStart)
                    out.write(apkSigningBlock)
                    copyRange(raf, out, cdStart, eocdStart - cdStart)

                    val cdBytesCount = (eocdStart - cdStart).toInt()
                    val entryCount = cdRecords.size
                    val newCdOffset = (cdStart + apkSigningBlock.size).toInt()
                    val finalEocd = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
                        putInt(0x06054b50)
                        putShort(0)
                        putShort(0)
                        putShort(entryCount.toShort())
                        putShort(entryCount.toShort())
                        putInt(cdBytesCount)
                        putInt(newCdOffset)
                        putShort(0)
                    }.array()
                    out.write(finalEocd)
                }
            }
        } finally {
            tempUnsigned.delete()
        }
    }

    private fun findEocdCentralDirOffset(file: File): Long {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            raf.seek(len - 6)
            val buf = ByteArray(4)
            raf.readFully(buf)
            return ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
        }
    }

    private fun computeV2ContentDigest(file: File, cdStart: Long, eocdStart: Long): ByteArray {
        val chunkDigests = mutableListOf<ByteArray>()
        RandomAccessFile(file, "r").use { raf ->
            // Sección 1: ZIP Entries
            hashSectionInChunks(raf, 0L, cdStart, chunkDigests)
            // Sección 2: Central Directory
            hashSectionInChunks(raf, cdStart, eocdStart - cdStart, chunkDigests)
            // Sección 3: EoCD (22 bytes)
            hashSectionInChunks(raf, eocdStart, file.length() - eocdStart, chunkDigests)
        }

        val topMd = MessageDigest.getInstance("SHA-256")
        val header = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
            .put(0x5A.toByte())
            .putInt(chunkDigests.size)
            .array()
        topMd.update(header)
        chunkDigests.forEach { topMd.update(it) }
        return topMd.digest()
    }

    private fun hashSectionInChunks(
        raf: RandomAccessFile,
        start: Long,
        length: Long,
        outDigests: MutableList<ByteArray>,
    ) {
        raf.seek(start)
        var remaining = length
        val buffer = ByteArray(64 * 1024)
        while (remaining > 0L) {
            val chunkSize = minOf(remaining, CHUNK_SIZE_BYTES.toLong()).toInt()
            val md = MessageDigest.getInstance("SHA-256")
            val chunkPrefix = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
                .put(0xA5.toByte())
                .putInt(chunkSize)
                .array()
            md.update(chunkPrefix)

            var leftInChunk = chunkSize
            while (leftInChunk > 0) {
                val read = raf.read(buffer, 0, minOf(leftInChunk, buffer.size))
                if (read <= 0) break
                md.update(buffer, 0, read)
                leftInChunk -= read
            }
            outDigests.add(md.digest())
            remaining -= chunkSize
        }
    }

    private fun buildV2SchemeBlock(
        digestBytes: ByteArray,
        privateKey: PrivateKey,
        certificate: X509Certificate,
    ): ByteArray {
        val digestRecord = lengthPrefixed(
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(SIG_ALG_RSA_PKCS1_V15_SHA256).array() +
                lengthPrefixed(digestBytes)
        )
        val digests = lengthPrefixed(digestRecord)
        val certificates = lengthPrefixed(lengthPrefixed(certificate.encoded))
        val additionalAttributes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array()

        val signedData = digests + certificates + additionalAttributes

        val signatureBytes = Signature.getInstance("SHA256withRSA").run {
            initSign(privateKey)
            update(signedData)
            sign()
        }

        val signatureRecord = lengthPrefixed(
            ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(SIG_ALG_RSA_PKCS1_V15_SHA256).array() +
                lengthPrefixed(signatureBytes)
        )
        val signatures = lengthPrefixed(signatureRecord)
        val publicKey = lengthPrefixed(certificate.publicKey.encoded)

        val signer = lengthPrefixed(signedData) + signatures + publicKey
        return lengthPrefixed(lengthPrefixed(signer))
    }

    private fun buildApkSigningBlock(v2Block: ByteArray): ByteArray {
        val pairLen = 4L + v2Block.size
        val pairsSize = 8 + pairLen
        // El tamaño total del bloque (incluyendo el uint64 inicial) debe ser múltiplo de 4096 idealmente,
        // pero el spec v2 acepta cualquier tamaño >= 32 bytes; aquí usamos APK_SIG_BLOCK_MIN_SIZE para limpieza.
        val rawSizeOfBlock = pairsSize + 8 + 16
        val paddedTotalSize = maxOf(APK_SIG_BLOCK_MIN_SIZE.toLong(), 8 + rawSizeOfBlock)
        val padSize = (paddedTotalSize - (8 + rawSizeOfBlock)).toInt()
        val finalSizeOfBlock = rawSizeOfBlock + padSize

        val out = ByteBuffer.allocate((8 + finalSizeOfBlock).toInt()).order(ByteOrder.LITTLE_ENDIAN)
        out.putLong(finalSizeOfBlock)
        // Par 1: APK Signature Scheme v2
        out.putLong(pairLen)
        out.putInt(APK_SIG_SCHEME_V2_BLOCK_ID)
        out.put(v2Block)
        // Padding ID opcional (0x42726577 Verity/padding convention si hace falta)
        if (padSize >= 12) {
            out.putLong((padSize - 8).toLong())
            out.putInt(0x42726577)
            out.put(ByteArray(padSize - 12))
        } else if (padSize > 0) {
            // Ajustar sizeOfBlock sin padding chunk suelto si <12
            val exactSizeOfBlock = rawSizeOfBlock
            val exactOut = ByteBuffer.allocate((8 + exactSizeOfBlock).toInt()).order(ByteOrder.LITTLE_ENDIAN)
            exactOut.putLong(exactSizeOfBlock)
            exactOut.putLong(pairLen)
            exactOut.putInt(APK_SIG_SCHEME_V2_BLOCK_ID)
            exactOut.put(v2Block)
            exactOut.putLong(exactSizeOfBlock)
            exactOut.put(APK_SIG_BLOCK_MAGIC)
            return exactOut.array()
        }
        out.putLong(finalSizeOfBlock)
        out.put(APK_SIG_BLOCK_MAGIC)
        return out.array()
    }

    private fun lengthPrefixed(data: ByteArray): ByteArray {
        return ByteBuffer.allocate(4 + data.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(data.size)
            .put(data)
            .array()
    }

    private fun deflateRaw(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(input.size)
        val buf = ByteArray(16 * 1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun copyRange(raf: RandomAccessFile, out: FileOutputStream, start: Long, length: Long) {
        raf.seek(start)
        var remaining = length
        val buf = ByteArray(64 * 1024)
        while (remaining > 0L) {
            val read = raf.read(buf, 0, minOf(remaining, buf.size.toLong()).toInt())
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
    }
}
