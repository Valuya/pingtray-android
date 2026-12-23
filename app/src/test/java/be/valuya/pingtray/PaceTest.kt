package be.valuya.pingtray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PaceTest {
    @Test fun fullSpeedUnlessTheScreenIsOffOnBattery() {
        assertTrue(Pace.full(saveBattery = true, screenOn = true, charging = false))
        assertTrue(Pace.full(saveBattery = true, screenOn = false, charging = true))
        assertTrue(Pace.full(saveBattery = false, screenOn = false, charging = false))
        assertFalse(Pace.full(saveBattery = true, screenOn = false, charging = false))
    }

    @Test fun neverFasterThanChosen() {
        assertEquals(2_000, Pace.period(2_000, 10_000, full = true))
        assertEquals(10_000, Pace.period(2_000, 10_000, full = false))
        assertEquals(30_000, Pace.period(30_000, 10_000, full = false))
    }

    @Test fun loopsMeetOnTheSameTicks() {
        val now = 1_000_003_400L
        assertEquals(0, (now + Pace.untilNextTick(now, 10_000)) % 10_000)
        assertEquals(0, (now + Pace.untilNextTick(now, 60_000)) % 10_000)
        assertEquals(10_000, Pace.untilNextTick(20_000, 10_000))
    }

    @Test fun retriesSlowDownThenStayAtTenMinutes() {
        assertEquals(listOf(30_000L, 30_000, 60_000, 120_000), (0..3).map { Pace.uploadDelay(it, true) })
        assertEquals(600_000, Pace.uploadDelay(50, true))
    }

    // metres along a line, kept in lat
    private val metres = { a: Fix, b: Fix -> abs(a.lat - b.lat).toFloat() }
    private fun at(m: Double, acc: Float) = Fix(0, m, 0.0, acc, null, null)

    @Test fun imprecisePositionsAreNotAMove() {
        val s = Stillness(300_000)
        s.reset(0)
        assertFalse(s.moved(at(0.0, 100f), 1_000, metres))
        assertFalse(s.moved(at(120.0, 100f), 100_000, metres))
        assertFalse(s.still(299_999))
        assertTrue(s.still(300_000))
    }

    @Test fun atRestTheBestPositionIsRepeated() {
        val s = Stillness(300_000)
        s.reset(0)
        assertEquals(null, s.heartbeat(600_000, 0))
        s.moved(at(0.0, 100f), 1_000, metres)
        s.moved(at(10.0, 8f), 2_000, metres)
        s.moved(at(30.0, 300f), 3_000, metres)
        assertEquals(null, s.heartbeat(200_000, 3_000))
        assertEquals(at(10.0, 8f).copy(ts = 303_000), s.heartbeat(303_000, 3_000))
    }

    @Test fun walkingAwayIsAMove() {
        val s = Stillness(300_000)
        s.reset(0)
        s.moved(at(0.0, 5f), 0, metres)
        assertFalse(s.moved(at(40.0, 5f), 200_000, metres))
        assertTrue(s.moved(at(70.0, 5f), 250_000, metres))
        assertFalse(s.still(500_000))
    }
}
