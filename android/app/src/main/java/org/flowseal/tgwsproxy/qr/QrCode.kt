package org.flowseal.tgwsproxy.qr

/**
 * Minimal self-contained QR Code encoder: byte mode, error correction level M, versions 1..10,
 * automatic mask selection (penalty rules). Structure follows the ISO/IEC 18004 algorithm.
 */
class QrCode private constructor(val version: Int, val mask: Int, private val modules: BooleanArray) {
    val size: Int = version * 4 + 17

    fun get(x: Int, y: Int): Boolean = modules[y * size + x]

    /** Row-major matrix, true = dark module. */
    fun toMatrix(): BooleanArray = modules.copyOf()

    companion object {
        private val ECC_PER_BLOCK = intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26)
        private val NUM_BLOCKS = intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5)
        private val ALIGN = arrayOf(
            intArrayOf(), intArrayOf(6, 18), intArrayOf(6, 22), intArrayOf(6, 26), intArrayOf(6, 30),
            intArrayOf(6, 34), intArrayOf(6, 22, 38), intArrayOf(6, 24, 42), intArrayOf(6, 26, 46),
            intArrayOf(6, 28, 50),
        )
        const val MAX_VERSION = 10

        private fun rawModules(ver: Int): Int {
            var r = (16 * ver + 128) * ver + 64
            if (ver >= 2) {
                val n = ver / 7 + 2
                r -= (25 * n - 10) * n - 55
                if (ver >= 7) r -= 36
            }
            return r
        }

        private fun dataCodewords(ver: Int): Int =
            rawModules(ver) / 8 - ECC_PER_BLOCK[ver - 1] * NUM_BLOCKS[ver - 1]

        /** Returns null if [text] does not fit in version 10 at level M. */
        fun encode(text: String, minVersion: Int = 1): QrCode? {
            val data = text.toByteArray(Charsets.UTF_8)
            var ver = minVersion.coerceIn(1, MAX_VERSION)
            while (true) {
                val countBits = if (ver <= 9) 8 else 16
                val need = 4 + countBits + data.size * 8
                if (need <= dataCodewords(ver) * 8) break
                ver++
                if (ver > MAX_VERSION) return null
            }
            val countBits = if (ver <= 9) 8 else 16
            val bits = ArrayList<Boolean>()
            fun put(v: Int, n: Int) { for (i in n - 1 downTo 0) bits.add(((v shr i) and 1) != 0) }
            put(4, 4)
            put(data.size, countBits)
            for (b in data) put(b.toInt() and 0xFF, 8)
            val cap = dataCodewords(ver) * 8
            put(0, minOf(4, cap - bits.size))
            while (bits.size % 8 != 0) bits.add(false)
            var pad = 0xEC
            while (bits.size < cap) { put(pad, 8); pad = pad xor (0xEC xor 0x11) }
            val cw = ByteArray(bits.size / 8)
            for (i in bits.indices) if (bits[i]) cw[i shr 3] = (cw[i shr 3].toInt() or (0x80 shr (i and 7))).toByte()

            val all = addEccAndInterleave(cw, ver)
            return build(ver, all)
        }

        private fun addEccAndInterleave(data: ByteArray, ver: Int): ByteArray {
            val nb = NUM_BLOCKS[ver - 1]
            val eccLen = ECC_PER_BLOCK[ver - 1]
            val rawCw = rawModules(ver) / 8
            val numShort = nb - rawCw % nb
            val shortLen = rawCw / nb
            val div = rsDivisor(eccLen)
            val blocks = ArrayList<ByteArray>()
            var k = 0
            for (i in 0 until nb) {
                val dl = shortLen - eccLen + (if (i < numShort) 0 else 1)
                val d = data.copyOfRange(k, k + dl)
                k += dl
                val ecc = rsRemainder(d, div)
                val blk = ByteArray(shortLen + 1)
                // data padded at the position of the missing byte for short blocks
                System.arraycopy(d, 0, blk, 0, d.size)
                System.arraycopy(ecc, 0, blk, shortLen + 1 - eccLen, eccLen)
                blocks.add(blk)
            }
            val out = ByteArray(rawCw)
            var o = 0
            for (i in 0..shortLen) {
                for (j in 0 until nb) {
                    if (i != shortLen - eccLen || j >= numShort) {
                        out[o++] = blocks[j][i]
                    }
                }
            }
            return out
        }

        private fun gfMul(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) {
                z = (z shl 1) xor ((z ushr 7) * 0x11D)
                z = z xor (((y ushr i) and 1) * x)
            }
            return z
        }

        private fun rsDivisor(degree: Int): IntArray {
            val r = IntArray(degree)
            r[degree - 1] = 1
            var root = 1
            for (i in 0 until degree) {
                for (j in 0 until degree) {
                    r[j] = gfMul(r[j], root)
                    if (j + 1 < degree) r[j] = r[j] xor r[j + 1]
                }
                root = gfMul(root, 0x02)
            }
            return r
        }

        private fun rsRemainder(data: ByteArray, div: IntArray): ByteArray {
            val r = IntArray(div.size)
            for (b in data) {
                val f = (b.toInt() and 0xFF) xor r[0]
                for (i in 0 until r.size - 1) r[i] = r[i + 1]
                r[r.size - 1] = 0
                for (i in r.indices) r[i] = r[i] xor gfMul(div[i], f)
            }
            return ByteArray(r.size) { r[it].toByte() }
        }

        private class Grid(val size: Int) {
            val m = BooleanArray(size * size)
            val fn = BooleanArray(size * size)
            fun set(x: Int, y: Int, dark: Boolean) { m[y * size + x] = dark; fn[y * size + x] = true }
        }

        private fun bit(v: Int, i: Int) = ((v ushr i) and 1) != 0

        private fun build(ver: Int, codewords: ByteArray): QrCode {
            val size = ver * 4 + 17
            val g = Grid(size)
            // timing
            for (i in 0 until size) { g.set(6, i, i % 2 == 0); g.set(i, 6, i % 2 == 0) }
            // finders with separators
            for (c in listOf(intArrayOf(3, 3), intArrayOf(size - 4, 3), intArrayOf(3, size - 4))) {
                for (dy in -4..4) for (dx in -4..4) {
                    val x = c[0] + dx
                    val y = c[1] + dy
                    if (x in 0 until size && y in 0 until size) {
                        val d = maxOf(Math.abs(dx), Math.abs(dy))
                        g.set(x, y, d != 2 && d != 4)
                    }
                }
            }
            // alignment
            val ap = ALIGN[ver - 1]
            for (i in ap.indices) for (j in ap.indices) {
                if ((i == 0 && j == 0) || (i == 0 && j == ap.size - 1) || (i == ap.size - 1 && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2) {
                    g.set(ap[i] + dx, ap[j] + dy, maxOf(Math.abs(dx), Math.abs(dy)) != 1)
                }
            }
            drawFormat(g, 0) // reserve
            if (ver >= 7) {
                var rem = ver
                for (i in 0 until 12) rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
                val bits = (ver shl 12) or rem
                for (i in 0 until 18) {
                    val a = size - 11 + i % 3
                    val b = i / 3
                    g.set(a, b, bit(bits, i))
                    g.set(b, a, bit(bits, i))
                }
            }
            // data placement
            var i = 0
            var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (vert in 0 until size) {
                    for (j in 0..1) {
                        val x = right - j
                        val upward = ((right + 1) and 2) == 0
                        val y = if (upward) size - 1 - vert else vert
                        if (!g.fn[y * size + x] && i < codewords.size * 8) {
                            g.m[y * size + x] = bit(codewords[i ushr 3].toInt() and 0xFF, 7 - (i and 7))
                            i++
                        }
                    }
                }
                right -= 2
            }
            // choose mask
            var best = 0
            var bestPen = Int.MAX_VALUE
            for (mk in 0 until 8) {
                applyMask(g, mk)
                drawFormat(g, mk)
                val p = penalty(g)
                if (p < bestPen) { bestPen = p; best = mk }
                applyMask(g, mk) // undo
            }
            applyMask(g, best)
            drawFormat(g, best)
            return QrCode(ver, best, g.m)
        }

        private fun applyMask(g: Grid, mk: Int) {
            val s = g.size
            for (y in 0 until s) for (x in 0 until s) {
                val inv = when (mk) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (x / 3 + y / 2) % 2 == 0
                    5 -> x * y % 2 + x * y % 3 == 0
                    6 -> (x * y % 2 + x * y % 3) % 2 == 0
                    else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                }
                if (inv && !g.fn[y * s + x]) g.m[y * s + x] = !g.m[y * s + x]
            }
        }

        /** Level M format bits = 0b00. */
        private fun drawFormat(g: Grid, mask: Int) {
            val s = g.size
            val data = (0 shl 3) or mask
            var rem = data
            for (i in 0 until 10) rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
            val bits = ((data shl 10) or rem) xor 0x5412
            for (i in 0..5) g.set(8, i, bit(bits, i))
            g.set(8, 7, bit(bits, 6))
            g.set(8, 8, bit(bits, 7))
            g.set(7, 8, bit(bits, 8))
            for (i in 9..14) g.set(14 - i, 8, bit(bits, i))
            for (i in 0..7) g.set(s - 1 - i, 8, bit(bits, i))
            for (i in 8..14) g.set(8, s - 15 + i, bit(bits, i))
            g.set(8, s - 8, true)
        }

        private fun penalty(g: Grid): Int {
            val s = g.size
            var result = 0
            fun at(x: Int, y: Int) = g.m[y * s + x]
            // rows and columns: runs and finder-like patterns
            for (dir in 0..1) {
                for (a in 0 until s) {
                    var runColor = false
                    var runLen = 0
                    val hist = IntArray(7)
                    fun addHist(len: Int) {
                        var l = len
                        if (hist[0] == 0) l += s
                        for (k in 6 downTo 1) hist[k] = hist[k - 1]
                        hist[0] = l
                    }
                    fun countPatterns(): Int {
                        val n = hist[1]
                        val core = n > 0 && hist[2] == n && hist[3] == n * 3 && hist[4] == n && hist[5] == n
                        return (if (core && hist[0] >= n * 4 && hist[6] >= n) 1 else 0) +
                            (if (core && hist[6] >= n * 4 && hist[0] >= n) 1 else 0)
                    }
                    for (b in 0 until s) {
                        val c = if (dir == 0) at(b, a) else at(a, b)
                        if (c == runColor) {
                            runLen++
                            if (runLen == 5) result += 3 else if (runLen > 5) result++
                        } else {
                            addHist(runLen)
                            if (!runColor) result += countPatterns() * 40
                            runColor = c
                            runLen = 1
                        }
                    }
                    // terminate run
                    if (runColor) { addHist(runLen); runLen = 0 }
                    runLen += s
                    addHist(runLen)
                    result += countPatterns() * 40
                }
            }
            // 2x2 blocks
            for (y in 0 until s - 1) for (x in 0 until s - 1) {
                val c = at(x, y)
                if (c == at(x + 1, y) && c == at(x, y + 1) && c == at(x + 1, y + 1)) result += 3
            }
            // balance
            var dark = 0
            for (v in g.m) if (v) dark++
            val total = s * s
            val k = (Math.abs(dark * 20 - total * 10) + total - 1) / total - 1
            result += k * 10
            return result
        }
    }
}
