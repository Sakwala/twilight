package dev.sakwala.twilight.home

/**
 * Bookkeeping for [SkyDrawable]'s background sky renders, free of the Android framework: which renders are queued or
 * running ([tryQueue], [done], main thread only) and which ones the drawable still wants ([wanted], set on the main
 * thread, read by the render thread before it allocates anything).
 */
internal class SkyRenders {
    /** One render: [sky] at a bitmap of [width] x [height], for [look] and (hour skies only) horizon [shift]. */
    data class Key(val sky: Sky, val width: Int, val height: Int, val look: LookChoice, val shift: Float)

    private val inFlight = HashSet<Key>()

    /** The renders the drawable would store now; replaced as a whole, so a reader on another thread sees one set. */
    @Volatile
    var wanted: Set<Key> = emptySet()

    /** Marks [k] queued and returns true, or returns false when the same render is already queued or running. */
    fun tryQueue(k: Key): Boolean = inFlight.add(k)

    /** Marks [k] finished (stored, dropped or failed), so it may be queued again. */
    fun done(k: Key) {
        inFlight.remove(k)
    }

    fun isInFlight(k: Key): Boolean = k in inFlight

    /** What the drawable does with a finished job. */
    enum class Outcome { STORE, RECYCLE, REQUEUE, NOTHING }

    /**
     * Marks [k] finished and decides what happens to it: a [rendered] bitmap still wanted and not [ready] in a slot
     * already is stored, any other rendered bitmap recycled; a job [skipped] as unwanted that is wanted again is queued
     * again (its request was refused while it still counted as queued); a failed render is left (the plain gradient stays).
     */
    fun finish(k: Key, rendered: Boolean, skipped: Boolean, ready: Boolean): Outcome {
        done(k)
        val want = isWanted(k) && !ready
        return when {
            rendered -> if (want) Outcome.STORE else Outcome.RECYCLE
            skipped && want -> Outcome.REQUEUE
            else -> Outcome.NOTHING
        }
    }

    /** True while the drawable still wants [k]'s result. */
    fun isWanted(k: Key): Boolean = k in wanted

    companion object {
        /** The horizon shift a render of [s] depends on: [shift] for the hour skies, 0 for the rest. */
        fun shiftFor(s: Sky, shift: Float): Float = if (s == Sky.TWILIGHT || s == Sky.GOLDEN) shift else 0f

        /**
         * The renders a mix of [from] and [to] wants for bitmaps of [width] x [height]; Dark has none (its plain
         * gradient is drawn).
         */
        fun wantedFor(from: Sky, to: Sky, width: Int, height: Int, look: LookChoice, shift: Float): Set<Key> =
            listOf(from, to).filter { it != Sky.DARK }
                .mapTo(HashSet()) { Key(it, width, height, look, shiftFor(it, shift)) }
    }
}
