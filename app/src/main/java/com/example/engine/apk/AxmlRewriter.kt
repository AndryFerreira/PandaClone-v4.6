package com.example.engine.apk

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Reescritor binario de AndroidManifest.xml (AXML / ResXMLTree).
 *
 * Modifica de forma segura:
 * - El atributo package del nodo <manifest> (también en Split APKs).
 * - android:label en <application> asignando el nombre personalizado del clon.
 * - Nombres relativos de clases (.MainActivity / MainActivity) expandiéndolos al paquete original
 *   para evitar ClassNotFoundException al cambiar el packageName.
 * - android:authorities en <provider> para evitar INSTALL_FAILED_CONFLICTING_PROVIDER.
 * - Permisos personalizados (<permission> / <uses-permission>) con prefijo del paquete original
 *   (ej. DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION) para evitar INSTALL_FAILED_DUPLICATE_PERMISSION.
 */
object AxmlRewriter {

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val UTF8_FLAG = 0x0100
    private const val TYPE_STRING = 0x03

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    private val CLASS_ATTR_ELEMENTS = setOf(
        "application",
        "activity",
        "activity-alias",
        "service",
        "receiver",
        "provider",
        "instrumentation",
    )

    fun rewriteManifest(
        axmlBytes: ByteArray,
        originalPackage: String,
        clonedPackage: String,
        customAppLabel: String?,
        cloneSlotTag: String,
    ): ByteArray {
        val buf = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        val fileType = buf.getShort(0).toInt() and 0xFFFF
        val fileHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        require(fileType == RES_XML_TYPE) { "Archivo AndroidManifest.xml binario inválido (type=$fileType)" }

        var pos = fileHeaderSize
        var stringPoolOffset = -1
        var stringPoolSize = 0
        while (pos + 8 <= axmlBytes.size) {
            val chunkType = buf.getShort(pos).toInt() and 0xFFFF
            val chunkSize = buf.getInt(pos + 4)
            if (chunkType == RES_STRING_POOL_TYPE) {
                stringPoolOffset = pos
                stringPoolSize = chunkSize
                break
            }
            if (chunkSize <= 0) break
            pos += chunkSize
        }
        require(stringPoolOffset >= 0) { "No se encontró StringPool en AndroidManifest.xml" }

        val pool = parseStringPool(axmlBytes, stringPoolOffset, stringPoolSize)
        val extraStrings = mutableListOf<String>()
        val extraIndexByValue = mutableMapOf<String, Int>()

        fun internNewString(value: String): Int {
            extraIndexByValue[value]?.let { return it }
            val existingIdx = pool.strings.indexOf(value)
            if (existingIdx >= 0) return existingIdx
            val newIndex = pool.strings.size + extraStrings.size
            extraStrings.add(value)
            extraIndexByValue[value] = newIndex
            return newIndex
        }

        // Clonar resto de chunks para poder modificar atributos in-place en bytes
        val tailStart = stringPoolOffset + stringPoolSize
        val tailBytes = axmlBytes.copyOfRange(tailStart, axmlBytes.size)
        val tailBuf = ByteBuffer.wrap(tailBytes).order(ByteOrder.LITTLE_ENDIAN)

        var detectedOriginalPkg = originalPackage
        var tPos = 0
        while (tPos + 8 <= tailBytes.size) {
            val cType = tailBuf.getShort(tPos).toInt() and 0xFFFF
            val cSize = tailBuf.getInt(tPos + 4)
            if (cSize <= 0 || tPos + cSize > tailBytes.size) break

            if (cType == RES_XML_START_ELEMENT_TYPE && cSize >= 36) {
                val elemNameIdx = tailBuf.getInt(tPos + 20)
                val elemName = pool.strings.getOrNull(elemNameIdx).orEmpty()
                val attrStart = tailBuf.getShort(tPos + 24).toInt() and 0xFFFF
                val attrSize = tailBuf.getShort(tPos + 26).toInt() and 0xFFFF
                val attrCount = tailBuf.getShort(tPos + 28).toInt() and 0xFFFF
                val nodeHeaderSize = tailBuf.getShort(tPos + 2).toInt() and 0xFFFF
                val attrsBase = tPos + nodeHeaderSize + attrStart

                // En <manifest>, asegurar el package original real del binario
                if (elemName == "manifest") {
                    for (i in 0 until attrCount) {
                        val aOff = attrsBase + i * attrSize
                        val nsIdx = tailBuf.getInt(aOff)
                        val nameIdx = tailBuf.getInt(aOff + 4)
                        val attrName = pool.strings.getOrNull(nameIdx)
                        if (nsIdx == -1 && attrName == "package") {
                            val rawIdx = tailBuf.getInt(aOff + 8)
                            val pkgStr = pool.strings.getOrNull(rawIdx)
                            if (!pkgStr.isNullOrBlank()) {
                                detectedOriginalPkg = pkgStr
                            }
                        }
                    }
                }

                for (i in 0 until attrCount) {
                    val aOff = attrsBase + i * attrSize
                    if (aOff + 20 > tailBytes.size) break
                    val nsIdx = tailBuf.getInt(aOff)
                    val nameIdx = tailBuf.getInt(aOff + 4)
                    val rawIdx = tailBuf.getInt(aOff + 8)
                    val dataType = tailBuf.get(aOff + 15).toInt() and 0xFF
                    val dataVal = tailBuf.getInt(aOff + 16)

                    val nsStr = if (nsIdx >= 0) pool.strings.getOrNull(nsIdx) else null
                    val attrName = pool.strings.getOrNull(nameIdx).orEmpty()
                    val currentStr = when {
                        rawIdx >= 0 -> pool.strings.getOrNull(rawIdx)
                        dataType == TYPE_STRING -> pool.strings.getOrNull(dataVal)
                        else -> null
                    }

                    fun setStringAttribute(newValue: String) {
                        val idx = internNewString(newValue)
                        tailBuf.putInt(aOff + 8, idx)
                        tailBuf.put(aOff + 15, TYPE_STRING.toByte())
                        tailBuf.putInt(aOff + 16, idx)
                    }

                    when {
                        elemName == "manifest" && nsIdx == -1 && attrName == "package" -> {
                            setStringAttribute(clonedPackage)
                        }
                        elemName == "manifest" && nsStr == ANDROID_NS && attrName == "sharedUserId" -> {
                            setStringAttribute("$clonedPackage.uid")
                        }
                        elemName == "application" && nsStr == ANDROID_NS && attrName == "label" && !customAppLabel.isNullOrBlank() -> {
                            setStringAttribute(customAppLabel)
                        }
                        elemName == "application" && nsStr == ANDROID_NS && attrName == "appComponentFactory" && currentStr != null -> {
                            expandClassName(currentStr, detectedOriginalPkg)?.let { setStringAttribute(it) }
                        }
                        elemName in CLASS_ATTR_ELEMENTS && nsStr == ANDROID_NS &&
                            (attrName == "name" || (elemName == "activity-alias" && attrName == "targetActivity")) &&
                            currentStr != null -> {
                            expandClassName(currentStr, detectedOriginalPkg)?.let { setStringAttribute(it) }
                        }
                        elemName == "provider" && nsStr == ANDROID_NS && attrName == "authorities" && currentStr != null -> {
                            val rewrittenAuth = rewriteAuthorities(
                                authorities = currentStr,
                                originalPkg = detectedOriginalPkg,
                                clonedPkg = clonedPackage,
                                slotTag = cloneSlotTag,
                            )
                            setStringAttribute(rewrittenAuth)
                        }
                        (elemName == "permission" || elemName == "uses-permission" || elemName == "uses-permission-sdk-23") &&
                            nsStr == ANDROID_NS && attrName == "name" && currentStr != null -> {
                            if (currentStr.startsWith("$detectedOriginalPkg.")) {
                                val suffix = currentStr.removePrefix(detectedOriginalPkg)
                                setStringAttribute("$clonedPackage$suffix")
                            }
                        }
                    }
                }
            }
            tPos += cSize
        }

        val allStrings = pool.strings + extraStrings
        val newPoolChunk = encodeStringPool(
            strings = allStrings,
            isUtf8 = pool.isUtf8,
            styleCount = pool.styleCount,
            styleOffsetsBytes = pool.styleOffsetsBytes,
            styleDataBytes = pool.styleDataBytes,
        )

        val totalSize = fileHeaderSize + newPoolChunk.size + tailBytes.size
        val out = ByteArrayOutputStream(totalSize)
        val header = ByteBuffer.allocate(fileHeaderSize).order(ByteOrder.LITTLE_ENDIAN)
        header.put(axmlBytes, 0, fileHeaderSize)
        header.putInt(4, totalSize)
        out.write(header.array())
        out.write(newPoolChunk)
        out.write(tailBytes)
        return out.toByteArray()
    }

    private fun expandClassName(rawName: String, originalPkg: String): String? {
        if (rawName.isBlank()) return null
        return when {
            rawName.startsWith(".") -> "$originalPkg$rawName"
            !rawName.contains(".") -> "$originalPkg.$rawName"
            else -> null
        }
    }

    private fun rewriteAuthorities(
        authorities: String,
        originalPkg: String,
        clonedPkg: String,
        slotTag: String,
    ): String {
        return authorities.split(";").mapIndexed { index, auth ->
            val trimmed = auth.trim()
            when {
                trimmed.isEmpty() -> trimmed
                trimmed.contains(originalPkg) -> trimmed.replace(originalPkg, clonedPkg)
                else -> "$clonedPkg.$slotTag.auth$index.$trimmed"
            }
        }.joinToString(";")
    }

    private data class ParsedStringPool(
        val strings: List<String>,
        val isUtf8: Boolean,
        val styleCount: Int,
        val styleOffsetsBytes: ByteArray,
        val styleDataBytes: ByteArray,
    )

    private fun parseStringPool(data: ByteArray, offset: Int, size: Int): ParsedStringPool {
        val buf = ByteBuffer.wrap(data, offset, size).slice().order(ByteOrder.LITTLE_ENDIAN)
        val headerSize = buf.getShort(2).toInt() and 0xFFFF
        val stringCount = buf.getInt(8)
        val styleCount = buf.getInt(12)
        val flags = buf.getInt(16)
        val stringsStart = buf.getInt(20)
        val stylesStart = buf.getInt(24)
        val isUtf8 = (flags and UTF8_FLAG) != 0

        val stringOffsets = IntArray(stringCount) { i ->
            buf.getInt(headerSize + i * 4)
        }

        val styleOffsetsStart = offset + headerSize + stringCount * 4
        val styleOffsetsBytes = if (styleCount > 0) {
            data.copyOfRange(styleOffsetsStart, styleOffsetsStart + styleCount * 4)
        } else {
            ByteArray(0)
        }

        val absStringsStart = offset + stringsStart
        val absStringsEnd = if (styleCount > 0 && stylesStart > 0) offset + stylesStart else offset + size

        val strings = List(stringCount) { i ->
            val strPos = absStringsStart + stringOffsets[i]
            if (isUtf8) readUtf8PoolString(data, strPos) else readUtf16PoolString(data, strPos)
        }

        val styleDataBytes = if (styleCount > 0 && stylesStart > 0 && absStringsEnd < offset + size) {
            data.copyOfRange(absStringsEnd, offset + size)
        } else {
            ByteArray(0)
        }

        return ParsedStringPool(
            strings = strings,
            isUtf8 = isUtf8,
            styleCount = styleCount,
            styleOffsetsBytes = styleOffsetsBytes,
            styleDataBytes = styleDataBytes,
        )
    }

    private fun readUtf8PoolString(data: ByteArray, startPos: Int): String {
        var pos = startPos
        // char length (1 or 2 bytes)
        val b0 = data[pos++].toInt() and 0xFF
        if ((b0 and 0x80) != 0) pos++
        // byte length (1 or 2 bytes)
        var byteLen = data[pos++].toInt() and 0xFF
        if ((byteLen and 0x80) != 0) {
            val low = data[pos++].toInt() and 0xFF
            byteLen = ((byteLen and 0x7F) shl 8) or low
        }
        return String(data, pos, byteLen.coerceAtMost(data.size - pos), StandardCharsets.UTF_8)
    }

    private fun readUtf16PoolString(data: ByteArray, startPos: Int): String {
        var pos = startPos
        val u0 = ((data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8))
        pos += 2
        var charLen = u0
        if ((u0 and 0x8000) != 0) {
            val u1 = ((data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8))
            pos += 2
            charLen = ((u0 and 0x7FFF) shl 16) or u1
        }
        val byteLen = (charLen * 2).coerceAtMost(data.size - pos)
        return String(data, pos, byteLen, StandardCharsets.UTF_16LE)
    }

    private fun encodeStringPool(
        strings: List<String>,
        isUtf8: Boolean,
        styleCount: Int,
        styleOffsetsBytes: ByteArray,
        styleDataBytes: ByteArray,
    ): ByteArray {
        val headerSize = 28
        val stringCount = strings.size
        val offsetsByteSize = stringCount * 4 + styleOffsetsBytes.size
        val stringsStart = headerSize + offsetsByteSize

        val stringOffsets = IntArray(stringCount)
        val stringsDataStream = ByteArrayOutputStream()

        strings.forEachIndexed { idx, value ->
            stringOffsets[idx] = stringsDataStream.size()
            if (isUtf8) {
                writeUtf8PoolString(stringsDataStream, value)
            } else {
                writeUtf16PoolString(stringsDataStream, value)
            }
        }

        // Alinear stringsData a 4 bytes antes de styleData (o fin de chunk)
        while ((stringsStart + stringsDataStream.size()) % 4 != 0) {
            stringsDataStream.write(0)
        }

        val stringsData = stringsDataStream.toByteArray()
        val stylesStart = if (styleCount > 0 && styleDataBytes.isNotEmpty()) {
            stringsStart + stringsData.size
        } else {
            0
        }

        val unpaddedTotal = stringsStart + stringsData.size + styleDataBytes.size
        val padding = (4 - (unpaddedTotal % 4)) % 4
        val chunkSize = unpaddedTotal + padding

        val out = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_STRING_POOL_TYPE.toShort())
        out.putShort(headerSize.toShort())
        out.putInt(chunkSize)
        out.putInt(stringCount)
        out.putInt(styleCount)
        out.putInt(if (isUtf8) UTF8_FLAG else 0)
        out.putInt(stringsStart)
        out.putInt(stylesStart)
        stringOffsets.forEach { out.putInt(it) }
        out.put(styleOffsetsBytes)
        out.put(stringsData)
        out.put(styleDataBytes)
        repeat(padding) { out.put(0) }
        return out.array()
    }

    private fun writeUtf8PoolString(out: ByteArrayOutputStream, value: String) {
        val charLen = value.length
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        writeUtf8Length(out, charLen)
        writeUtf8Length(out, bytes.size)
        out.write(bytes)
        out.write(0)
    }

    private fun writeUtf8Length(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7F) {
            out.write(((len shr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len and 0x7F)
        }
    }

    private fun writeUtf16PoolString(out: ByteArrayOutputStream, value: String) {
        val charLen = value.length
        if (charLen > 0x7FFF) {
            val high = ((charLen shr 16) and 0x7FFF) or 0x8000
            val low = charLen and 0xFFFF
            out.write(high and 0xFF)
            out.write((high shr 8) and 0xFF)
            out.write(low and 0xFF)
            out.write((low shr 8) and 0xFF)
        } else {
            out.write(charLen and 0xFF)
            out.write((charLen shr 8) and 0xFF)
        }
        val bytes = value.toByteArray(StandardCharsets.UTF_16LE)
        out.write(bytes)
        out.write(0)
        out.write(0)
    }
}
