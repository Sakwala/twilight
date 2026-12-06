package dev.sakwala.twilight.home

/**
 * Which of the TV's hardware inputs (Android's TV Input Framework) become tiles of the Inputs row, and in
 * which order. Pure, so it runs on the JVM; home/HomeShortcuts.kt turns the TV's TvInputInfo into [Input].
 */
object PassthroughInputs {
    /**
     * One input as the TV reports it. [label] is already the input's own label (custom label first),
     * blank when it has none; [parentId] is set for a device behind a socket (an HDMI-CEC player).
     */
    data class Input(
        val id: String,
        val label: String,
        val hdmi: Boolean,
        val passthrough: Boolean = true,
        val hidden: Boolean = false,
        val parentId: String? = null,
    )

    /**
     * Keeps the visible passthrough inputs with an id, leaves out a device whose socket is itself listed
     * (the socket's tile opens it), drops repeats of an id or of a label (first reported wins), and orders
     * HDMI inputs first, each group by label (numbers in natural order, unlabelled last).
     */
    fun choose(inputs: List<Input>): List<Input> {
        val ids = inputs.mapTo(HashSet()) { it.id }
        val seenLabels = HashSet<String>()
        return inputs
            .filter { it.passthrough && !it.hidden && it.id.isNotBlank() && (it.parentId == null || it.parentId !in ids) }
            .distinctBy { it.id }
            .filter { val key = it.label.trim().lowercase(); key.isEmpty() || seenLabels.add(key) }
            .sortedWith(
                compareBy<Input> { !it.hdmi }
                    .thenBy { it.label.isBlank() }
                    .thenComparator { a, b -> natural(a.label.trim(), b.label.trim()) }
                    .thenBy { it.id },
            )
    }

    /** Compares case-insensitively, runs of digits by value: "HDMI 2" before "HDMI 10". */
    internal fun natural(a: String, b: String): Int {
        val x = chunks(a)
        val y = chunks(b)
        for (i in 0 until minOf(x.size, y.size)) {
            val p = x[i]
            val q = y[i]
            val c = if (p[0].isDigit() && q[0].isDigit()) {
                val pn = p.trimStart('0')
                val qn = q.trimStart('0')
                if (pn.length != qn.length) pn.length - qn.length else pn.compareTo(qn)
            } else {
                p.compareTo(q, ignoreCase = true)
            }
            if (c != 0) return c
        }
        return x.size - y.size
    }

    private fun chunks(s: String): List<String> = Regex("\\d+|\\D+").findAll(s).map { it.value }.toList()
}
