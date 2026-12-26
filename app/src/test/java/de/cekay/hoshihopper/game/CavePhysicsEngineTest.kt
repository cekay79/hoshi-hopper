package de.cekay.hoshihopper.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CavePhysicsEngineTest {
    @Test
    fun nozzleForcesMatchTheReferenceFlight() {
        val left = CavePhysicsEngine(0)
        val right = CavePhysicsEngine(0)
        repeat(120) {
            left.step(true, false)
            right.step(false, true)
        }
        // One second holding L in the NADIR prototype.
        val s = left.state
        assertEquals(259.6116667603244, s.x, 1e-8)
        assertEquals(246.73979881759743, s.y, 1e-8)
        assertEquals(64.84790273585769, s.vx, 1e-8)
        assertEquals(-4.534494634763995, s.vy, 1e-8)
        assertEquals(0.5574256769886308, s.angle, 1e-8)
        assertEquals(-s.vx, right.state.vx, 0.0)
        assertEquals(s.y, right.state.y, 0.0)
        repeat(60) {
            left.step(true, true)
            right.step(false, false)
        }
        assertTrue(s.angle < 0.05 && s.vy < 0.0)
        assertTrue(right.state.vy > 0.0)
    }

    @Test
    fun landingLimitsAreInclusiveAndEnforcedBeforeRocks() {
        assertTrue(FlightLimits.canLand(-90.0, 0.0, FlightLimits.ANGLE))
        assertTrue(FlightLimits.canLand(90.0, 110.0, -FlightLimits.ANGLE))
        assertFalse(FlightLimits.canLand(0.0, -0.01, 0.0))
        assertFalse(FlightLimits.canLand(90.01, 0.0, 0.0))
        assertFalse(FlightLimits.canLand(0.0, 110.01, 0.0))
        assertFalse(FlightLimits.canLand(0.0, 0.0, -FlightLimits.ANGLE - 0.01))

        for (cave in CaveCatalog.caves) {
            fun touchdown(vx: Double, vy: Double, angle: Double, expected: FlightStatus) {
                val engine = CavePhysicsEngine(cave.id)
                val ship = engine.state
                ship.x = cave.goal.x
                ship.y = cave.goal.y - FlightLimits.FEET
                ship.vx = vx
                ship.vy = vy
                ship.angle = angle
                engine.step(false, false)
                assertEquals(expected, ship.status)
                val stopped = ship.copy()
                repeat(120) { engine.step(true, false) }
                assertEquals(stopped, ship)
            }
            touchdown(75.0, 95.0, 0.25, FlightStatus.LANDED)
            touchdown(-100.0, 0.0, 0.0, FlightStatus.CRASHED)
            touchdown(0.0, 120.0, 0.0, FlightStatus.CRASHED)
            touchdown(0.0, 0.0, 0.5, FlightStatus.CRASHED)
        }
    }

    @Test
    fun wallsSpanEachSectorAndIslandsAreSolid() {
        assertEquals(listOf(0, 0, 3, 4), CaveCatalog.caves.map { it.islands.size })
        assertEquals(listOf(2, 3, 3, 3), CaveCatalog.caves.map { it.checks.size })
        for (cave in CaveCatalog.caves) {
            for (wall in listOf(cave.top, cave.bottom)) {
                assertEquals(0.0, wall.first().x, 0.0)
                assertEquals(cave.width, wall.last().x, 0.0)
                assertTrue(wall.zipWithNext().all { (a, b) -> a.x < b.x })
                assertTrue(wall.all { it.y > 0.0 && it.y < 540.0 })
            }
            assertTrue(cave.bottom.zipWithNext().any { (a, b) ->
                a.x <= cave.goal.x - FlightLimits.PAD / 2 && b.x >= cave.goal.x + FlightLimits.PAD / 2 &&
                    a.y == cave.goal.y && b.y == cave.goal.y
            })
            val falling = CavePhysicsEngine(cave.id)
            repeat(360) { falling.step(false, false) }
            assertEquals(FlightStatus.CRASHED, falling.state.status)
            for (island in cave.islands) {
                // Check the closing segment, halfway between the last and first vertices.
                val engine = CavePhysicsEngine(cave.id)
                engine.state.x = (island.last().x + island.first().x) / 2.0
                engine.state.y = (island.last().y + island.first().y) / 2.0
                engine.step(true, true)
                assertEquals(FlightStatus.CRASHED, engine.state.status)
            }
        }
    }

    @Test
    fun allFourStartsAndElevenBeaconRestartsCanReachTheGoal() {
        for (cave in CaveCatalog.caves) {
            for (checkpoint in 0..cave.checks.size) {
                fly(cave.id, checkpoint, routes[cave.id])
            }
        }
    }

    @Test
    fun oppositeBranchesThroughKalderaAndSporendomAreNavigable() {
        fly(2, 0, alternateKaldera)
        fly(3, 0, alternateSporendom)
    }

    /** Test pilot samples the route every 100 ms and controls only the two nozzles. */
    private fun fly(index: Int, checkpoint: Int, route: List<Vec2>) {
        val engine = CavePhysicsEngine(index, checkpoint)
        val s = engine.state
        val goal = engine.sector.goal
        val start = if (checkpoint == 0) engine.sector.start else engine.sector.checks[checkpoint - 1]
        assertEquals(FlightState(start.x, start.y, checkpoint = checkpoint), s)
        val path = listOf(start) + route.filter { it.x > start.x + 50 } +
            listOf(Vec2(goal.x - 64, goal.y - 83), Vec2(goal.x - 15, goal.y - 12))

        fun desiredHeight(x: Double): Double {
            val i = path.indexOfFirst { it.x >= x }
            if (i < 0) return path.last().y
            if (i == 0) return path.first().y
            val a = path[i - 1]
            val b = path[i]
            return a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x)
        }

        for (tick in 0 until 1500) {
            if (s.status != FlightStatus.FLYING) break
            val speed = minOf(67.0, 0.82 * (goal.x - s.x))
            val error = desiredHeight(s.x + speed * 0.54) - s.y - 0.54 * s.vy
            val accelerate = s.vx + 0.17 * s.angle * 150 < speed
            val left = error < -5 || (error <= 5 && accelerate)
            val right = error < -5 || (error <= 5 && !accelerate)
            repeat(12) { engine.step(left, right) }
        }
        assertEquals("Sector $index, checkpoint $checkpoint: $s", FlightStatus.LANDED, s.status)
        assertEquals(engine.sector.checks.size, s.checkpoint)
        assertEquals(goal.y - FlightLimits.FEET, s.y, 0.0)
    }

    private fun waypoints(vararg xy: Int) =
        List(xy.size / 2) { Vec2(xy[it * 2].toDouble(), xy[it * 2 + 1].toDouble()) }

    private val routes = listOf(
        waypoints(
            900, 310,  1160, 258,  1420, 160,  1610, 137,  1840, 184,  2250, 340,
            2470, 310
        ),
        waypoints(
            440, 293,  657, 408,  760, 370,  1080, 148,  1200, 131,  1355, 209,
            1645, 405,  1720, 408,  1950, 240,  2150, 118,  2250, 123,  2410, 245,
            2630, 365,  2870, 270
        ),
        waypoints(
            450, 154,  710, 122,  1000, 171,  1200, 164,  1440, 154,  1640, 105,
            1830, 122,  2070, 256,  2250, 344,  2470, 380,  2640, 392,  2795, 352,
            2865, 307,  2990, 180,  3100, 158,  3290, 257
        ),
        waypoints(
            480, 386,  654, 413,  988, 397,  1100, 408,  1390, 394,  1560, 385,
            1670, 355,  1860, 161,  1970, 115,  2230, 126,  2340, 100,  2510, 157,
            2600, 216,  2680, 304,  2800, 419,  3050, 404,  3180, 375,  3280, 321,
            3460, 126,  3570, 131,  3710, 232
        )
    )

    private val alternateKaldera = waypoints(
        500, 365,  700, 406,  902, 364,  1160, 174,  1420, 358,  1700, 413,
        1950, 367,  2240, 356,  2420, 291,  2590, 136,  2720, 143,  2990, 180,
        3100, 158,  3290, 257
    )

    private val alternateSporendom = waypoints(
        550, 138,  730, 156,  898, 270,  1140, 403,  1380, 153,  1540, 117,
        1710, 128,  1990, 101,  2100, 196,  2152, 274,  2240, 324,  2480, 406,
        2830, 414,  2950, 263,  3010, 196,  3130, 162,  3220, 132,  3490, 118,
        3570, 131,  3710, 232
    )
}
