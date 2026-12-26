package de.cekay.hoshihopper.game

import kotlin.math.abs

enum class Phase { MENU, READY, FLYING, CRASH, PAUSE, LANDED }
enum class Cue { LAUNCH, BEACON, IMPACT, TOUCHDOWN }

/** Only immutable samples cross from the render thread to Compose. */
data class Hud(
    val phase: Phase = Phase.MENU,
    val index: Int = 0,
    val x: Double = 0.0,
    val vx: Double = 0.0,
    val vy: Double = 0.0,
    val angle: Double = 0.0,
    val checkpoint: Int = 0,
    val showBeacon: Boolean = false,
    val left: Boolean = false,
    val right: Boolean = false,
    val seconds: Double = 0.0,
    val impacts: Int = 0,
    val hardLanding: Boolean = false,
    val sound: Boolean = false
) {
    val sector get() = CaveCatalog.caves[index]
    val stars get() = (3 - impacts).coerceAtLeast(1)
}

/** The state machine has no Android or GL dependencies. All mutations run on one thread. */
internal class FlightSession(private val cue: (Cue) -> Unit = {}) {
    var engine = CavePhysicsEngine(0)
        private set
    var phase = Phase.MENU
        private set
    var clock = 0.0
        private set
    var crashAge = -1.0
        private set
    private var previousPhase = Phase.READY
    private var accumulator = 0.0
    private var elapsedTicks = 0L
    private var impacts = 0
    private var hardLanding = false
    private var beaconUntil = 0.0
    private var touch = 0
    private var keyboard = 0
    val left get() = (touch or keyboard) and 1 != 0
    val right get() = (touch or keyboard) and 2 != 0

    private fun switch(next: Phase) {
        touch = 0
        keyboard = 0
        phase = next
        accumulator = 0.0
    }

    fun menu() = switch(Phase.MENU)

    fun select(delta: Int) {
        if (phase != Phase.MENU) return
        val count = CaveCatalog.caves.size
        engine = CavePhysicsEngine((engine.index + delta + count) % count)
    }

    fun begin(index: Int = engine.index) {
        elapsedTicks = 0
        impacts = 0
        clock = 0.0
        hardLanding = false
        prepare(index, 0)
    }

    private fun prepare(index: Int, checkpoint: Int) {
        engine = CavePhysicsEngine(index, checkpoint)
        crashAge = -1.0
        beaconUntil = 0.0
        switch(Phase.READY)
    }

    fun pause() {
        if (phase == Phase.FLYING || phase == Phase.READY) {
            previousPhase = phase
            switch(Phase.PAUSE)
        }
    }

    fun proceed() {
        when (phase) {
            Phase.PAUSE -> switch(previousPhase)
            Phase.LANDED -> if (engine.index == CaveCatalog.caves.lastIndex) menu() else begin(engine.index + 1)
            else -> Unit
        }
    }

    fun input(mask: Int, fromKeys: Boolean = false) {
        if (phase != Phase.FLYING && phase != Phase.READY) return
        if (phase == Phase.READY && mask != 0) {
            switch(Phase.FLYING)
            cue(Cue.LAUNCH)
        }
        if (fromKeys) keyboard = mask else touch = mask
    }

    fun advance(delta: Double) {
        if (phase == Phase.PAUSE || phase == Phase.LANDED || phase == Phase.MENU) return
        // Discard long stalls, e.g. after Android restores an EGL context.
        val dt = delta.coerceIn(0.0, 0.06)
        clock += dt
        if (phase == Phase.CRASH) {
            crashAge += dt
            if (crashAge >= 0.87) prepare(engine.index, engine.state.checkpoint)
            return
        }
        if (phase != Phase.FLYING) return
        accumulator += dt
        val s = engine.state
        while (accumulator >= FlightLimits.DT) {
            val check = s.checkpoint
            engine.step(left, right)
            elapsedTicks++
            accumulator -= FlightLimits.DT
            if (s.checkpoint != check) {
                beaconUntil = clock + 1.5
                cue(Cue.BEACON)
            }
            when (s.status) {
                FlightStatus.CRASHED -> {
                    impacts++
                    val goal = engine.sector.goal
                    hardLanding = abs(goal.x - s.x) < 84 && s.y > goal.y - 40
                    crashAge = 0.0
                    switch(Phase.CRASH)
                    cue(Cue.IMPACT)
                }
                FlightStatus.LANDED -> {
                    switch(Phase.LANDED)
                    cue(Cue.TOUCHDOWN)
                }
                FlightStatus.FLYING -> Unit
            }
        }
    }

    fun snapshot(sound: Boolean = false): Hud {
        val s = engine.state
        return Hud(phase, engine.index, s.x, s.vx, s.vy, s.angle, s.checkpoint,
            clock < beaconUntil, left, right, elapsedTicks * FlightLimits.DT, impacts, hardLanding, sound)
    }
}
