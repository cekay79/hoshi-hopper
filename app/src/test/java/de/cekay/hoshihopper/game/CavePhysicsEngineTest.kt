package de.cekay.hoshihopper.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CavePhysicsEngineTest {

    @Test
    fun `twin thrusters lift spaceship straight up against gravity`() {
        val engine = CavePhysicsEngine()
        engine.resetCave(0)
        engine.screen = ScreenMode.PLAYING
        val startY = engine.shipY

        repeat(30) {
            engine.step(1f / 60f, inLeft = true, inRight = true)
        }

        assertTrue("Expected ship to climb above start pad", engine.shipY > startY + 8f)
        assertEquals("Expected upright angle when both thumbs held", 0f, engine.shipAngle, 0.02f)
        assertTrue(engine.nozzleL && engine.nozzleR)
    }

    @Test
    fun `direct vs nozzle physics tilt ship in expected directions`() {
        val directEngine = CavePhysicsEngine().apply {
            resetCave(0)
            screen = ScreenMode.PLAYING
            tuning = FlightTuning(thrusterLogic = ThrusterLogic.DIRECT)
        }
        repeat(15) {
            directEngine.step(1f / 60f, inLeft = true, inRight = false)
        }
        assertTrue("DIRECT mode left thumb should tilt nose left (< 0)", directEngine.shipAngle < -0.15f)
        assertFalse(directEngine.nozzleL)
        assertTrue("Tilting left physically fires right wing nozzle", directEngine.nozzleR)

        val nozzleEngine = CavePhysicsEngine().apply {
            resetCave(0)
            screen = ScreenMode.PLAYING
            tuning = FlightTuning(thrusterLogic = ThrusterLogic.NOZZLE_PHYSICS)
        }
        repeat(15) {
            nozzleEngine.step(1f / 60f, inLeft = true, inRight = false)
        }
        assertTrue("NOZZLE_PHYSICS mode left thumb should fire left nozzle and tilt right (> 0)", nozzleEngine.shipAngle > 0.15f)
        assertTrue(nozzleEngine.nozzleL)
        assertFalse(nozzleEngine.nozzleR)
    }

    @Test
    fun `all three cave biomes build valid geometry with 3 crystals and 3 pads`() {
        CaveCatalog.caves.forEachIndexed { idx, biome ->
            val geom = CaveWorldBuilder.build(biome)
            assertEquals("Cave $idx should have 3 crystals", 3, geom.crystals.size)
            assertEquals("Cave $idx should have Start, Refuel, and Goal pads", 3, geom.pads.size)
            assertTrue("Cave $idx should have wall segments", geom.segments.size > 20)
        }
    }
}
