package de.cekay.hoshihopper.game

import de.cekay.hoshihopper.game.FlightLimits.DT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightSessionTest {
    private val cues = mutableListOf<Cue>()
    private val session = FlightSession { cues.add(it) }

    @Test
    fun menuWrapsAndReadyWaitsForThrustEvenAfterPause() {
        session.input(3)
        assertEquals(Phase.MENU, session.phase)
        session.select(-1)
        assertEquals(CaveCatalog.caves.last(), session.snapshot().sector)
        session.select(1)
        session.begin()
        val ready = session.snapshot()
        assertEquals(Phase.READY, ready.phase)
        assertEquals(0, ready.index)
        session.select(1)
        session.pause()
        assertEquals(Phase.PAUSE, session.phase)
        session.input(3)
        session.proceed()
        session.input(0)
        repeat(60) { session.advance(1.0 / 60) }
        assertEquals(ready, session.snapshot())
        assertTrue(cues.isEmpty())
    }

    @Test
    fun touchAndKeyboardCombineAndPauseClearsEachSource() {
        session.begin()
        session.input(1)
        session.input(2, fromKeys = true)
        session.advance(DT)
        val both = session.snapshot(sound = true)
        assertEquals(Phase.FLYING, both.phase)
        assertTrue(both.sound && both.left && both.right && both.vy < 0.0)
        session.input(0)
        session.advance(DT)
        val right = session.snapshot()
        assertFalse(right.left || right.sound)
        assertTrue(right.right && right.vx < 0.0 && right.angle < 0.0)
        assertTrue(both.left) // An earlier sample stays immutable.

        session.input(1)
        session.pause()
        val paused = session.snapshot()
        val clock = session.clock
        assertEquals(Phase.PAUSE, paused.phase)
        assertFalse(paused.left || paused.right)
        session.input(3)
        session.input(3, fromKeys = true)
        session.advance(1.0)
        assertEquals(paused, session.snapshot())
        assertEquals(clock, session.clock, 0.0)
        session.proceed()
        assertEquals(paused.copy(phase = Phase.FLYING), session.snapshot())
        session.advance(DT)
        assertEquals(3 * DT, session.snapshot().seconds, 0.0)
        assertEquals(listOf(Cue.LAUNCH), cues)
    }

    @Test
    fun simulationIsIndependentOfFrameRateAndDiscardsLongStalls() {
        fun fly(hz: Int): Hud {
            session.begin()
            session.input(1, fromKeys = true)
            repeat(hz) { session.advance(1.0 / hz) }
            return session.snapshot()
        }
        val expected = fly(120)
        assertEquals(1.0, expected.seconds, 0.0)
        for (rate in listOf(30, 60, 240)) assertEquals(expected, fly(rate))

        session.advance(-1.0)
        assertEquals(expected, session.snapshot())
        session.advance(5.0)
        assertEquals((120 + 7) * DT, session.snapshot().seconds, 0.0)
    }

    @Test
    fun beaconIsAnnouncedOnceAndSurvivesARealWallImpact() {
        session.begin()
        val beacon = session.engine.sector.checks.first()
        session.engine.state.apply {
            x = beacon.x
            y = beacon.y
        }
        session.input(1)
        session.advance(DT)
        val saved = session.snapshot()
        assertTrue(saved.showBeacon)
        assertEquals(1, saved.checkpoint)
        repeat(182) { session.advance(DT) }
        assertFalse(session.snapshot().showBeacon)

        // Coast into the floor, then wait for the explosion to finish.
        session.input(0)
        for (tick in 0 until 240) {
            session.advance(DT)
            if (session.phase == Phase.CRASH) break
        }
        val crash = session.snapshot()
        assertEquals(Phase.CRASH, crash.phase)
        assertFalse(crash.hardLanding)
        assertEquals(1, crash.impacts)
        session.input(3)
        repeat(100) { session.advance(DT) }
        assertEquals(Phase.CRASH, session.phase)
        repeat(10) { session.advance(DT) }
        val retry = session.snapshot()
        assertEquals(Phase.READY, retry.phase)
        assertEquals(FlightState(beacon.x, beacon.y, checkpoint = 1), session.engine.state)
        assertEquals(crash.seconds, retry.seconds, 0.0)
        assertEquals(2, retry.stars)
        assertFalse(retry.showBeacon || retry.left || retry.right)
        assertEquals(listOf(Cue.LAUNCH, Cue.BEACON, Cue.IMPACT), cues)
    }

    @Test
    fun hardLandingsLowerStarsUntilRestart() {
        session.begin(1)
        repeat(3) { attempt ->
            touchDown(130.0)
            assertEquals(Phase.CRASH, session.phase)
            assertTrue(session.snapshot().hardLanding)
            repeat(110) { session.advance(DT) }
            assertEquals(Phase.READY, session.phase)
            assertEquals(attempt + 1, session.snapshot().impacts)
            assertEquals(0, session.snapshot().checkpoint)
        }
        touchDown(50.0)
        assertEquals(Phase.LANDED, session.phase)
        assertEquals(1, session.snapshot().stars)
        session.begin()
        val reset = session.snapshot()
        assertEquals(1, reset.index)
        assertEquals(3, reset.stars)
        assertEquals(0, reset.impacts)
        assertFalse(reset.hardLanding)
        assertEquals(0.0, reset.seconds, 0.0)
    }

    @Test
    fun singleTouchdownAdvancesToNextSectorAndFinalLandingReturnsToMenu() {
        session.begin()
        for (index in CaveCatalog.caves.indices) {
            assertEquals(Phase.READY, session.phase)
            assertEquals(index, session.engine.index)
            assertEquals(0.0, session.snapshot().seconds, 0.0)
            touchDown(50.0)
            val landed = session.snapshot()
            assertEquals(Phase.LANDED, landed.phase)
            assertEquals(DT, landed.seconds, 0.0)
            assertFalse(landed.left || landed.right)
            session.input(3)
            session.pause()
            session.advance(1.0)
            assertEquals(landed, session.snapshot())
            assertEquals(index + 1, cues.count { it == Cue.TOUCHDOWN })
            session.proceed()
        }
        assertEquals(Phase.MENU, session.phase)
        assertEquals(CaveCatalog.caves.lastIndex, session.snapshot().index)
    }

    private fun touchDown(speed: Double) {
        val goal = session.engine.sector.goal
        session.engine.state.apply {
            x = goal.x
            y = goal.y - FlightLimits.FEET
            vy = speed
        }
        session.input(3)
        // The first physics tick must end the flight even when more ticks are queued.
        session.advance(0.05)
    }
}
