package com.plum0.jabralibre

/**
 * Battery state as reported by topic `1202` (reply type `d1`, push type `11`).
 *
 * Observed record (Elite 10, firmware 4.6.0):
 *
 *     80 5a 00 00 02 | 15 00 50 | 05 00 55
 *     ^  ^     ^  ^    ^^ ^^ ^^
 *     |  |     |  |    one entry per component: id, flags, percent
 *     |  |     |  count of entries that follow
 *     |  level of the reporting (primary) bud
 *     flags — 0x80 seen whenever a level is present
 *
 * The header level belongs to the *primary* bud, the one currently holding the
 * link to the phone, and entry `05` to the other one. Which side is primary
 * can change at any time; the buds announce it as push class `07` on topic
 * `0d4c` (`00` left, `01` right). Entry `15` is the charging case.
 */
data class Battery(
    val left: Int?,
    val right: Int?,
    val case: Int?
) {
    val isEmpty: Boolean get() = left == null && right == null && case == null

    companion object {
        private const val ID_SECONDARY = 0x05
        private const val ID_CASE = 0x15

        /** `payload` is everything after the two topic bytes. */
        fun parse(payload: ByteArray, primaryIsRight: Boolean): Battery? {
            if (payload.size < 5) return null
            fun pct(b: Byte): Int? = (b.toInt() and 0xff).takeIf { it in 0..100 }

            val primary = pct(payload[1])
            var secondary: Int? = null
            var hasSecondary = false
            var case: Int? = null

            val count = payload[4].toInt() and 0xff
            var at = 5
            repeat(count) {
                if (at + 2 > payload.lastIndex) return@repeat
                val level = pct(payload[at + 2])
                when (payload[at].toInt() and 0xff) {
                    ID_SECONDARY -> { secondary = level; hasSecondary = true }
                    ID_CASE -> case = level
                }
                at += 3
            }
            // The 75t reports a single bud level and no entry 05; that one is
            // shown as before, whatever its push class 07 may mean.
            val b = if (hasSecondary && primaryIsRight) Battery(secondary, primary, case)
                else Battery(primary, secondary, case)
            return if (b.isEmpty) null else b
        }
    }
}
