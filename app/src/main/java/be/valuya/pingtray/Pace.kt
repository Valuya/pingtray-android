package be.valuya.pingtray

/**
 * How often things happen. With the screen off and on battery, every probe wakes
 * the radio, which then stays up for seconds: probes are rarer, and all loops
 * tick on the same multiples of the clock so that one wake-up serves them all.
 */
object Pace {
    const val SLOW_PING_MS = 10_000L
    const val SLOW_HTTP_MS = 60_000L
    const val UPLOAD_MS = 30_000L
    const val SLOW_UPLOAD_MS = 120_000L
    const val MAX_RETRY_MS = 600_000L

    fun full(saveBattery: Boolean, screenOn: Boolean, charging: Boolean) = !saveBattery || screenOn || charging

    /** Never faster than what was chosen in the settings. */
    fun period(chosenMs: Long, slowMs: Long, full: Boolean) = if (full) chosenMs else maxOf(chosenMs, slowMs)

    /** Until the next multiple of [periodMs], the same instant for every loop. */
    fun untilNextTick(now: Long, periodMs: Long) = periodMs - now % periodMs

    /** The laptop is often simply off: ask less and less, up to 10 minutes. */
    fun uploadDelay(failures: Int, full: Boolean): Long {
        val base = if (full) UPLOAD_MS else SLOW_UPLOAD_MS
        return if (failures == 0) base else minOf(MAX_RETRY_MS, base shl minOf(failures - 1, 10))
    }
}

/** Decides from the positions themselves whether the phone is staying in one place. */
class Stillness(private val stillAfterMs: Long = 300_000L) {
    private var anchor: Fix? = null
    private var lastMove = 0L

    fun reset(now: Long) {
        anchor = null
        lastMove = now
    }

    /** True when this position is really elsewhere, not just imprecise. */
    fun moved(f: Fix, now: Long, distance: (Fix, Fix) -> Float): Boolean {
        val a = anchor
        if (a == null) {
            anchor = f
            return false
        }
        val doubt = maxOf(a.acc ?: 100f, f.acc ?: 100f)
        // a better fix of the same place makes a better reference
        if (distance(a, f) <= maxOf(60f, doubt * 1.5f)) {
            if ((f.acc ?: 100f) < (a.acc ?: 100f)) anchor = f
            return false
        }
        anchor = f
        lastMove = now
        return true
    }

    fun still(now: Long) = now - lastMove >= stillAfterMs
}
