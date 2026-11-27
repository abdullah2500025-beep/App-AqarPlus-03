package com.example.domain.receipts

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.abs

/**
 * Pure Kotlin offline QR Code matrix encoder (ISO/IEC 18004, Versions 1..10, Byte mode UTF-8, ECC Level M).
 * Zero external dependencies; renders identically on Compose Canvas, Android Bitmap, and PdfDocument Canvas.
 */
data class QrCodeMatrix(
    val size: Int,
    val modules: BooleanArray
) {
    fun isDark(x: Int, y: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size) return false
        return modules[y * size + x]
    }

    fun toBitmap(
        pixelSize: Int = 320,
        darkColor: Int = Color.BLACK,
        lightColor: Int = Color.WHITE,
        quietModules: Int = 2
    ): Bitmap {
        val total = size + quietModules * 2
        val bmp = Bitmap.createBitmap(pixelSize, pixelSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(lightColor)
        val paint = Paint().apply {
            color = darkColor
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        val cell = pixelSize.toFloat() / total.toFloat()
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (isDark(x, y)) {
                    val left = (x + quietModules) * cell
                    val top = (y + quietModules) * cell
                    canvas.drawRect(left, top, left + cell + 0.35f, top + cell + 0.35f, paint)
                }
            }
        }
        return bmp
    }

    fun drawOnCanvas(
        canvas: Canvas,
        bounds: RectF,
        darkColor: Int = Color.BLACK,
        lightColor: Int = Color.WHITE,
        quietModules: Int = 2
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lightColor
            style = Paint.Style.FILL
        }
        canvas.drawRect(bounds, bgPaint)

        val fgPaint = Paint().apply {
            color = darkColor
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        val side = minOf(bounds.width(), bounds.height())
        val total = size + quietModules * 2
        val cell = side / total.toFloat()
        val startX = bounds.left + (bounds.width() - side) / 2f
        val startY = bounds.top + (bounds.height() - side) / 2f

        for (y in 0 until size) {
            for (x in 0 until size) {
                if (isDark(x, y)) {
                    val l = startX + (x + quietModules) * cell
                    val t = startY + (y + quietModules) * cell
                    canvas.drawRect(l, t, l + cell + 0.2f, t + cell + 0.2f, fgPaint)
                }
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QrCodeMatrix) return false
        return size == other.size && modules.contentEquals(other.modules)
    }

    override fun hashCode(): Int = 31 * size + modules.contentHashCode()
}

object QrCodeEncoder {

    private data class VersionSpec(
        val version: Int,
        val totalDataBytes: Int,
        val eccBytesPerBlock: Int,
        val group1Blocks: Int,
        val group1DataBytes: Int,
        val group2Blocks: Int = 0,
        val group2DataBytes: Int = 0,
        val alignmentCoords: IntArray = intArrayOf()
    )

    // ISO/IEC 18004 ECC Level M specifications for Versions 1..10
    private val versionsM = listOf(
        VersionSpec(1, 16, 10, 1, 16),
        VersionSpec(2, 28, 16, 1, 28, alignmentCoords = intArrayOf(6, 18)),
        VersionSpec(3, 44, 26, 1, 44, alignmentCoords = intArrayOf(6, 22)),
        VersionSpec(4, 64, 18, 2, 32, alignmentCoords = intArrayOf(6, 26)),
        VersionSpec(5, 86, 24, 2, 43, alignmentCoords = intArrayOf(6, 30)),
        VersionSpec(6, 108, 16, 4, 27, alignmentCoords = intArrayOf(6, 34)),
        VersionSpec(7, 124, 18, 4, 31, alignmentCoords = intArrayOf(6, 22, 38)),
        VersionSpec(8, 154, 22, 2, 38, 2, 39, alignmentCoords = intArrayOf(6, 24, 42)),
        VersionSpec(9, 182, 22, 3, 36, 2, 37, alignmentCoords = intArrayOf(6, 26, 46)),
        VersionSpec(10, 216, 26, 4, 43, 1, 44, alignmentCoords = intArrayOf(6, 28, 50))
    )

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) {
                x = x xor 0x11D
            }
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    fun encode(payload: String): QrCodeMatrix {
        val rawBytes = payload.toByteArray(Charsets.UTF_8)
        val spec = versionsM.firstOrNull { spec ->
            val charCountBits = if (spec.version <= 9) 8 else 16
            val capacityBits = spec.totalDataBytes * 8
            val neededBits = 4 + charCountBits + rawBytes.size * 8
            neededBits <= capacityBits
        } ?: versionsM.last()

        val maxPayloadBytes = (spec.totalDataBytes * 8 - 4 - if (spec.version <= 9) 8 else 16) / 8
        val dataBytes = if (rawBytes.size > maxPayloadBytes) rawBytes.copyOf(maxPayloadBytes) else rawBytes

        val bits = BitBuffer()
        // Byte mode indicator = 0100
        bits.append(0b0100, 4)
        val countBits = if (spec.version <= 9) 8 else 16
        bits.append(dataBytes.size, countBits)
        dataBytes.forEach { b -> bits.append(b.toInt() and 0xFF, 8) }

        val targetBits = spec.totalDataBytes * 8
        val terminator = minOf(4, targetBits - bits.size)
        if (terminator > 0) bits.append(0, terminator)
        while (bits.size % 8 != 0) bits.append(0, 1)

        var padToggle = true
        while (bits.size < targetBits) {
            bits.append(if (padToggle) 0xEC else 0x11, 8)
            padToggle = !padToggle
        }

        val dataCodewords = bits.toByteArray()
        val interleaved = interleaveBlocksAndEcc(dataCodewords, spec)

        val size = spec.version * 4 + 17
        val baseModules = BooleanArray(size * size)
        val isFunction = BooleanArray(size * size)

        placeFinderAndSeparators(baseModules, isFunction, size)
        placeAlignmentPatterns(baseModules, isFunction, size, spec.alignmentCoords)
        placeTimingPatterns(baseModules, isFunction, size)
        // Dark module
        setFunction(baseModules, isFunction, size, 8, 4 * spec.version + 9, true)
        // Reserve format info (filled after mask chosen)
        reserveFormatAndVersion(isFunction, size, spec.version)

        placeDataBits(baseModules, isFunction, size, interleaved)

        var bestMask = 0
        var bestScore = Int.MAX_VALUE
        var bestGrid = baseModules
        for (mask in 0 until 8) {
            val candidate = baseModules.copyOf()
            applyMask(candidate, isFunction, size, mask)
            writeFormatInfo(candidate, size, mask)
            if (spec.version >= 7) {
                writeVersionInfo(candidate, size, spec.version)
            }
            val score = penaltyScore(candidate, size)
            if (score < bestScore) {
                bestScore = score
                bestMask = mask
                bestGrid = candidate
            }
        }
        return QrCodeMatrix(size = size, modules = bestGrid)
    }

    private fun interleaveBlocksAndEcc(data: ByteArray, spec: VersionSpec): ByteArray {
        val totalBlocks = spec.group1Blocks + spec.group2Blocks
        val dataBlocks = ArrayList<ByteArray>(totalBlocks)
        val eccBlocks = ArrayList<ByteArray>(totalBlocks)
        val poly = rsGeneratorPoly(spec.eccBytesPerBlock)

        var offset = 0
        for (b in 0 until totalBlocks) {
            val len = if (b < spec.group1Blocks) spec.group1DataBytes else spec.group2DataBytes
            val block = data.copyOfRange(offset, offset + len)
            offset += len
            dataBlocks += block
            eccBlocks += rsComputeRemainder(block, poly, spec.eccBytesPerBlock)
        }

        val maxDataLen = maxOf(spec.group1DataBytes, spec.group2DataBytes)
        val result = ArrayList<Byte>(spec.totalDataBytes + totalBlocks * spec.eccBytesPerBlock)
        for (i in 0 until maxDataLen) {
            for (block in dataBlocks) {
                if (i < block.size) result += block[i]
            }
        }
        for (i in 0 until spec.eccBytesPerBlock) {
            for (ecc in eccBlocks) {
                result += ecc[i]
            }
        }
        return result.toByteArray()
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: ByteArray, gen: IntArray, eccLen: Int): ByteArray {
        val rem = IntArray(eccLen)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, eccLen - 1)
            rem[eccLen - 1] = 0
            if (factor != 0) {
                for (i in 0 until eccLen) {
                    rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
                }
            }
        }
        return ByteArray(eccLen) { rem[it].toByte() }
    }

    private fun setFunction(grid: BooleanArray, fn: BooleanArray, size: Int, x: Int, y: Int, dark: Boolean) {
        if (x !in 0 until size || y !in 0 until size) return
        grid[y * size + x] = dark
        fn[y * size + x] = true
    }

    private fun placeFinderAndSeparators(grid: BooleanArray, fn: BooleanArray, size: Int) {
        val corners = listOf(0 to 0, size - 7 to 0, 0 to size - 7)
        for ((cx, cy) in corners) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val x = cx + dx
                    val y = cy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dark = if (dx in 0..6 && dy in 0..6) {
                        val dist = maxOf(abs(dx - 3), abs(dy - 3))
                        dist != 2
                    } else {
                        false
                    }
                    setFunction(grid, fn, size, x, y, dark)
                }
            }
        }
    }

    private fun placeAlignmentPatterns(grid: BooleanArray, fn: BooleanArray, size: Int, coords: IntArray) {
        if (coords.isEmpty()) return
        for (cy in coords) {
            for (cx in coords) {
                if (fn[cy * size + cx]) continue
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val dist = maxOf(abs(dx), abs(dy))
                        setFunction(grid, fn, size, cx + dx, cy + dy, dist != 1)
                    }
                }
            }
        }
    }

    private fun placeTimingPatterns(grid: BooleanArray, fn: BooleanArray, size: Int) {
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            if (!fn[6 * size + i]) setFunction(grid, fn, size, i, 6, dark)
            if (!fn[i * size + 6]) setFunction(grid, fn, size, 6, i, dark)
        }
    }

    private fun reserveFormatAndVersion(fn: BooleanArray, size: Int, version: Int) {
        for (i in 0..8) {
            if (i != 6) {
                fn[8 * size + i] = true
                fn[i * size + 8] = true
            }
        }
        for (i in 0..7) {
            fn[8 * size + (size - 1 - i)] = true
            fn[(size - 1 - i) * size + 8] = true
        }
        if (version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    fn[i * size + (size - 11 + j)] = true
                    fn[(size - 11 + j) * size + i] = true
                }
            }
        }
    }

    private fun placeDataBits(grid: BooleanArray, fn: BooleanArray, size: Int, data: ByteArray) {
        var bitIdx = 0
        val totalBits = data.size * 8
        var upward = true
        var x = size - 1
        while (x >= 1) {
            if (x == 6) x -= 1
            for (step in 0 until size) {
                val y = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val col = x - dx
                    val idx = y * size + col
                    if (!fn[idx]) {
                        val dark = if (bitIdx < totalBits) {
                            ((data[bitIdx ushr 3].toInt() ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else {
                            false
                        }
                        grid[idx] = dark
                        bitIdx++
                    }
                }
            }
            upward = !upward
            x -= 2
        }
    }

    private fun applyMask(grid: BooleanArray, fn: BooleanArray, size: Int, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (fn[y * size + x]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (y / 2 + x / 3) % 2 == 0
                    5 -> (x * y) % 2 + (x * y) % 3 == 0
                    6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                    else -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                }
                if (invert) {
                    grid[y * size + x] = !grid[y * size + x]
                }
            }
        }
    }

    private fun writeFormatInfo(grid: BooleanArray, size: Int, mask: Int) {
        // ECC Level M indicator = 00
        val data = (0b00 shl 3) or mask
        var rem = data shl 10
        for (i in 14 downTo 10) {
            if (((rem ushr i) and 1) != 0) {
                rem = rem xor (0b10100110111 shl (i - 10))
            }
        }
        val bits = ((data shl 10) or rem) xor 0b101010000010010

        for (i in 0..5) setBit(grid, size, 8, i, ((bits ushr i) and 1) != 0)
        setBit(grid, size, 8, 7, ((bits ushr 6) and 1) != 0)
        setBit(grid, size, 8, 8, ((bits ushr 7) and 1) != 0)
        setBit(grid, size, 7, 8, ((bits ushr 8) and 1) != 0)
        for (i in 9..14) setBit(grid, size, 14 - i, 8, ((bits ushr i) and 1) != 0)

        for (i in 0..7) setBit(grid, size, size - 1 - i, 8, ((bits ushr i) and 1) != 0)
        for (i in 8..14) setBit(grid, size, 8, size - 15 + i, ((bits ushr i) and 1) != 0)
    }

    private fun writeVersionInfo(grid: BooleanArray, size: Int, version: Int) {
        var rem = version shl 12
        for (i in 17 downTo 12) {
            if (((rem ushr i) and 1) != 0) {
                rem = rem xor (0x1F25 shl (i - 12))
            }
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            setBit(grid, size, a, b, dark)
            setBit(grid, size, b, a, dark)
        }
    }

    private fun setBit(grid: BooleanArray, size: Int, x: Int, y: Int, dark: Boolean) {
        grid[y * size + x] = dark
    }

    private fun penaltyScore(grid: BooleanArray, size: Int): Int {
        var penalty = 0
        // Rule 1: 5+ consecutive same-color modules
        for (y in 0 until size) {
            var run = 1
            var prev = grid[y * size]
            for (x in 1 until size) {
                val cur = grid[y * size + x]
                if (cur == prev) run++ else {
                    if (run >= 5) penalty += 3 + (run - 5)
                    prev = cur
                    run = 1
                }
            }
            if (run >= 5) penalty += 3 + (run - 5)
        }
        for (x in 0 until size) {
            var run = 1
            var prev = grid[x]
            for (y in 1 until size) {
                val cur = grid[y * size + x]
                if (cur == prev) run++ else {
                    if (run >= 5) penalty += 3 + (run - 5)
                    prev = cur
                    run = 1
                }
            }
            if (run >= 5) penalty += 3 + (run - 5)
        }
        // Rule 2: 2x2 blocks
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = grid[y * size + x]
                if (c == grid[y * size + x + 1] &&
                    c == grid[(y + 1) * size + x] &&
                    c == grid[(y + 1) * size + x + 1]
                ) {
                    penalty += 3
                }
            }
        }
        // Rule 4: dark ratio
        var darkCount = 0
        for (m in grid) if (m) darkCount++
        val total = size * size
        val k = kotlin.math.abs(darkCount * 20 - total * 10) / total
        penalty += k * 10
        return penalty
    }

    private class BitBuffer {
        private val bytes = ArrayList<Byte>()
        var size = 0
            private set

        fun append(value: Int, bitLength: Int) {
            for (i in bitLength - 1 downTo 0) {
                val bit = ((value ushr i) and 1) == 1
                val byteIdx = size ushr 3
                if (byteIdx >= bytes.size) bytes.add(0)
                if (bit) {
                    val shift = 7 - (size and 7)
                    bytes[byteIdx] = (bytes[byteIdx].toInt() or (1 shl shift)).toByte()
                }
                size++
            }
        }

        fun toByteArray(): ByteArray = bytes.toByteArray()
    }
}
