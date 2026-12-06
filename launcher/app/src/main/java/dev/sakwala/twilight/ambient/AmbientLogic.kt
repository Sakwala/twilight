package dev.sakwala.twilight.ambient

/** Pure rules of the ambient screen ([AmbientDream]). No Android types, so they run on the JVM. */
object AmbientLogic {
    /** Places the text block visits: the cells of a 3 x 3 grid inside the safe margins. */
    const val POSITIONS = 9

    /**
     * The cells (row * 3 + column) in visiting order, one per minute: a nine-minute cycle that crosses the
     * screen at every step, so the block never stays in a place two minutes running (the last cell, 3, is not
     * the first, 0, either).
     */
    private val ORDER = intArrayOf(0, 5, 7, 2, 4, 6, 1, 8, 3)

    /** The grid cell (row * 3 + column) for the minute [epochMinute] (minutes since the epoch). */
    fun cell(epochMinute: Long): Int = ORDER[Math.floorMod(epochMinute, POSITIONS.toLong()).toInt()]

    /**
     * The block's offset from the top-left safe margin for [epochMinute]: [freeW] and [freeH] are the room left
     * once the margins and the block itself are taken from the screen (a negative room counts as none).
     * Returns `[x, y]`, each between 0 and the room.
     */
    fun offset(epochMinute: Long, freeW: Int, freeH: Int): IntArray {
        val c = cell(epochMinute)
        val w = maxOf(0, freeW)
        val h = maxOf(0, freeH)
        return intArrayOf(w * (c % 3) / 2, h * (c / 3) / 2)
    }

    /**
     * The order to show [size] pictures in: every index from 0 until [size] once, shuffled by [seed]
     * (Fisher-Yates with a fixed 64-bit generator, so the same size and seed give the same order on any JVM).
     */
    fun shuffle(size: Int, seed: Long): IntArray {
        val out = IntArray(maxOf(0, size)) { it }
        var x = seed xor 0x5DEECE66DL
        for (i in out.size - 1 downTo 1) {
            // xorshift64*: enough spread for a slideshow, no allocation.
            x = x xor (x ushr 12)
            x = x xor (x shl 25)
            x = x xor (x ushr 27)
            val r = (x * 2685821657736338717L) ushr 1
            val j = (r % (i + 1)).toInt()
            val t = out[i]
            out[i] = out[j]
            out[j] = t
        }
        return out
    }

    /**
     * The smallest power-of-two `inSampleSize` that brings a [width] x [height] picture within [maxW] x [maxH]
     * (1 when it already fits; 1 for an unknown size).
     */
    fun sampleSize(width: Int, height: Int, maxW: Int, maxH: Int): Int {
        if (width <= 0 || height <= 0 || maxW <= 0 || maxH <= 0) return 1
        var s = 1
        while ((width + s - 1) / s > maxW || (height + s - 1) / s > maxH) s *= 2
        return s
    }
}
