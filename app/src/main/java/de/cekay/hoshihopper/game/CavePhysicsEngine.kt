package de.cekay.hoshihopper.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class PadKind { START, REFUEL, GOAL }

data class LandingPad(
    val x: Float,
    val y: Float,
    val width: Float,
    val kind: PadKind,
    val label: String
)

data class WallSegment(val a: Vec2, val b: Vec2)

data class DecoCrystal(val x: Float, val y: Float, val dir: Int, val size: Float)

data class StarCrystal(
    val id: Int,
    val x: Float,
    val y: Float,
    var collected: Boolean = false,
    val bobOffset: Float
)

data class ExhaustParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val size: Float,
    val colorHex: Long,
    var life: Float = 1.0f,
    val decay: Float,
    val isStar: Boolean
)

data class ComicPopup(
    var x: Float,
    var y: Float,
    val text: String,
    val colorHex: Long,
    var life: Float = 1.0f
)

class CaveGeometry(
    val biome: CaveBiome,
    val leftPts: List<Vec2>,
    val rightPts: List<Vec2>,
    val segments: List<WallSegment>,
    val pads: List<LandingPad>,
    val crystals: List<StarCrystal>,
    val decoCrystals: List<DecoCrystal>
)

object CaveWorldBuilder {

    fun samplePath(path: List<ControlPoint>, y: Float): Pair<Float, Float> {
        if (y <= path.first().y) return path.first().centerX to path.first().halfWidth
        val last = path.last()
        if (y >= last.y) return last.centerX to last.halfWidth

        for (i in 0 until path.size - 1) {
            val a = path[i]
            val b = path[i + 1]
            if (y >= a.y && y <= b.y) {
                val t = (y - a.y) / (b.y - a.y)
                val s = t * t * (3f - 2f * t)
                val cx = a.centerX + (b.centerX - a.centerX) * s
                val hw = a.halfWidth + (b.halfWidth - a.halfWidth) * s
                return cx to hw
            }
        }
        return 0f to 160f
    }

    fun build(biome: CaveBiome): CaveGeometry {
        val step = 45f
        val maxY = biome.height + 160f
        val leftPts = mutableListOf<Vec2>()
        val rightPts = mutableListOf<Vec2>()
        val segments = mutableListOf<WallSegment>()
        val decoCrystals = mutableListOf<DecoCrystal>()

        var y = -20f
        while (y <= maxY + 0.1f) {
            val (cx, hw) = samplePath(biome.path, y)
            val padSafe = if (y < 140f || y > biome.height - 140f) 0.15f else 1.0f
            val jagL = (sin(y * 0.037f + biome.id * 1.9f) * 14f + cos(y * 0.083f) * 7f) * padSafe
            val jagR = (cos(y * 0.041f + biome.id * 2.7f) * 14f + sin(y * 0.079f) * 7f) * padSafe

            val lx = cx - hw + jagL
            val rx = cx + hw + jagR
            leftPts.add(Vec2(lx, y))
            rightPts.add(Vec2(rx, y))

            val rowIdx = (y / step).roundToInt()
            if (y > 120f && y < biome.height - 100f && rowIdx % 3 == 0) {
                val onLeft = (rowIdx % 2 == 0)
                decoCrystals.add(
                    DecoCrystal(
                        x = if (onLeft) lx + 4f else rx - 4f,
                        y = y,
                        dir = if (onLeft) 1 else -1,
                        size = 13f + abs(sin(y)) * 10f
                    )
                )
            }
            y += step
        }

        for (i in 0 until leftPts.size - 1) {
            segments.add(WallSegment(leftPts[i], leftPts[i + 1]))
            segments.add(WallSegment(rightPts[i], rightPts[i + 1]))
        }
        segments.add(WallSegment(leftPts.first(), rightPts.first()))
        segments.add(WallSegment(leftPts.last(), rightPts.last()))

        val pads = listOf(
            LandingPad(0f, 18f, 112f, PadKind.START, "START"),
            LandingPad(biome.refuelPad.x, biome.refuelPad.y, biome.refuelPadWidth, PadKind.REFUEL, "ENERGIE ⚡"),
            LandingPad(0f, biome.height - 30f, 116f, PadKind.GOAL, "ZIEL ★")
        )

        val crystals = biome.crystals.mapIndexed { idx, v ->
            StarCrystal(
                id = idx,
                x = v.x,
                y = v.y,
                collected = false,
                bobOffset = idx * 2.1f
            )
        }

        return CaveGeometry(biome, leftPts, rightPts, segments, pads, crystals, decoCrystals)
    }
}

interface SimulationCallbacks {
    fun onStarCollected(totalGot: Int) {}
    fun onSoftBounce() {}
    fun onHardBump(remainingHearts: Int) {}
    fun onRefueled() {}
    fun onCaveCompleted(caveIndex: Int, earnedStars: Int, crystalsGot: Int, flightTimeSec: Float) {}
    fun onCaveFailed(reason: String) {}
}

class CavePhysicsEngine(
    private val callbacks: SimulationCallbacks = object : SimulationCallbacks {}
) {
    var caveIndex: Int = 0
        private set
    var geom: CaveGeometry = CaveWorldBuilder.build(CaveCatalog.caves[0])
        private set

    var screen: ScreenMode = ScreenMode.TITLE
    var tuning: FlightTuning = FlightTuning()

    var timeSec: Float = 0f
    var flightTimeSec: Float = 0f
    var shake: Float = 0f
    var hasFlownOnce: Boolean = false

    var shipX: Float = 0f
    var shipY: Float = 49f
    var shipVx: Float = 0f
    var shipVy: Float = 0f
    var shipAngle: Float = 0f // radians: 0 = UP, + = nose tilted RIGHT, - = nose tilted LEFT
    val shipRadius: Float = 20f

    var fuel: Float = 100f
    var hearts: Int = 3
    var invulnSec: Float = 0f
    var landed: Boolean = true
    var gearDeploy: Float = 1f
    var crystalsGot: Int = 0

    var nozzleL: Boolean = false
    var nozzleR: Boolean = false

    var mikaMood: MikaMood = MikaMood.HAPPY
    var mikaSpeech: String = "Beide Daumen = Voller Schub!"
    private var mikaHoldSec: Float = 0f

    var lastRunWon: Boolean = false
    var earnedStars: Int = 0
    var resultReason: String = ""
    var safeLandingHint: SafeLandingHint = SafeLandingHint.NONE

    val particles = mutableListOf<ExhaustParticle>()
    val popups = mutableListOf<ComicPopup>()
    private val rng = Random(42)

    fun resetCave(index: Int = caveIndex) {
        caveIndex = index.coerceIn(0, CaveCatalog.caves.lastIndex)
        geom = CaveWorldBuilder.build(CaveCatalog.caves[caveIndex])
        shipX = 0f
        shipY = 49f
        shipVx = 0f
        shipVy = 0f
        shipAngle = 0f
        fuel = 100f
        hearts = 3
        invulnSec = 0f
        landed = true
        gearDeploy = 1f
        crystalsGot = 0
        nozzleL = false
        nozzleR = false
        flightTimeSec = 0f
        shake = 0f
        safeLandingHint = SafeLandingHint.NONE
        particles.clear()
        popups.clear()
        setMika(MikaMood.HAPPY, "Beide Daumen = Voller Schub!", 3.0f)
    }

    fun setMika(mood: MikaMood, text: String, holdSec: Float = 1.8f) {
        mikaMood = mood
        mikaSpeech = text
        mikaHoldSec = holdSec
    }

    fun snapshot(): GameHudSnapshot = GameHudSnapshot(
        screen = screen,
        caveIndex = caveIndex,
        starsCollected = crystalsGot,
        totalStars = geom.crystals.size,
        fuelPct = fuel.roundToInt().coerceIn(0, 100),
        hearts = hearts,
        mikaMood = mikaMood,
        mikaSpeech = mikaSpeech,
        flightTimeSec = flightTimeSec,
        lastRunWon = lastRunWon,
        earnedStars = earnedStars,
        resultReason = resultReason,
        safeLandingHint = safeLandingHint,
        hasFlownOnce = hasFlownOnce,
        tuning = tuning
    )

    fun step(dtRaw: Float, inLeft: Boolean, inRight: Boolean) {
        val dt = dtRaw.coerceIn(0.001f, 0.04f)
        val cave = geom.biome
        timeSec += dt

        if (screen == ScreenMode.TITLE) {
            shipX = sin(timeSec * 1.1f) * 34f
            shipY = 140f + sin(timeSec * 2.1f) * 14f
            shipAngle = cos(timeSec * 1.1f) * 0.16f
            gearDeploy = 0f
            nozzleL = true
            nozzleR = true
            spawnWingExhaust(-1, false)
            spawnWingExhaust(1, false)
            stepParticles(dt)
            return
        }

        if (screen != ScreenMode.PLAYING) return

        if (inLeft || inRight) {
            hasFlownOnce = true
        }

        flightTimeSec += dt
        if (invulnSec > 0f) invulnSec = max(0f, invulnSec - dt)
        if (shake > 0f) shake = max(0f, shake - dt * 22f)
        if (mikaHoldSec > 0f) mikaHoldSec -= dt

        val bothHeld = inLeft && inRight
        val oneHeld = (inLeft || inRight) && !bothHeld
        val maxTiltRad = (tuning.maxTiltDeg * PI.toFloat()) / 180f
        val hasFuel = tuning.kidsMode || fuel > 0.2f

        var steerDir = 0
        if (oneHeld) {
            steerDir = if (tuning.thrusterLogic == ThrusterLogic.DIRECT) {
                if (inLeft) -1 else 1
            } else {
                // NOZZLE_PHYSICS: Left thumb fires Left wing nozzle -> lifts left wing -> tilts Right (+1)
                if (inLeft) 1 else -1
            }
        }

        val targetTilt = steerDir * maxTiltRad
        val turnRate = when {
            bothHeld -> 11.0f
            oneHeld -> 9.5f
            else -> 4.6f
        }
        shipAngle += (targetTilt - shipAngle) * min(1f, turnRate * dt)

        nozzleL = hasFuel && (bothHeld || steerDir > 0)
        nozzleR = hasFuel && (bothHeld || steerDir < 0)
        val isThrusting = nozzleL || nozzleR

        if (isThrusting) {
            landed = false
            val pwr = if (bothHeld) 1.06f else 0.70f
            val thrustAcc = cave.thrust * tuning.thrustMult * pwr
            shipVx += sin(shipAngle) * thrustAcc * dt
            shipVy += cos(shipAngle) * thrustAcc * dt

            if (!tuning.kidsMode) {
                val burnRate = if (bothHeld) 6.4f else 3.6f
                fuel = max(0f, fuel - burnRate * dt)
            }

            if (nozzleL) spawnWingExhaust(-1, bothHeld)
            if (nozzleR) spawnWingExhaust(1, bothHeld)

            if (mikaHoldSec <= 0f) {
                if (bothHeld) {
                    setMika(MikaMood.THRUST, "Zwillings-Schub aktiv! ▲", 0.6f)
                } else {
                    setMika(MikaMood.HAPPY, if (steerDir < 0) "Kurve nach links!" else "Kurve nach rechts!", 0.5f)
                }
            }
        }

        if (!landed) {
            val grav = cave.gravity * tuning.gravityMult
            shipVy -= grav * dt

            if (cave.windX != 0f && shipY > 220f && shipY < cave.height - 200f) {
                val breeze = sin(timeSec * 1.15f) * cave.windX
                shipVx += breeze * dt
            }

            for (up in cave.updrafts) {
                if (abs(shipX - up.x) < up.radius && shipY >= up.y && shipY <= up.y + up.height) {
                    shipVy += 250f * dt
                    if (rng.nextFloat() < 0.35f) {
                        spawnParticles(
                            x = up.x + (rng.nextFloat() - 0.5f) * up.radius,
                            y = shipY - 25f,
                            vx = 0f,
                            vy = 95f,
                            colorHex = 0xFFFFD43B,
                            count = 1,
                            size = 4.5f
                        )
                    }
                }
            }

            shipVx *= 0.84f.pow(dt)
            shipVy *= 0.94f.pow(dt)

            shipX += shipVx * dt
            shipY += shipVy * dt

            if (shipVy < -140f && mikaHoldSec <= 0f) {
                setMika(MikaMood.FAST, "Huiii! Beide Daumen zum Bremsen!", 0.8f)
            } else if (!isThrusting && mikaHoldSec <= 0f) {
                setMika(MikaMood.HAPPY, "Gleiten... Beide Daumen = Schub!", 0.8f)
            }
        }

        // Landing gear & Safe-Landing approach assistant
        var nearPad = false
        var hint = SafeLandingHint.NONE
        for (pad in geom.pads) {
            val distY = shipY - (pad.y + 10f)
            if (abs(shipX - pad.x) < pad.width * 0.85f && distY > -15f && distY < 135f) {
                nearPad = true
            }
            if (!landed && (pad.kind != PadKind.START || flightTimeSec >= 3f)) {
                if (distY > 0f && distY < 170f && abs(shipX - pad.x) < pad.width * 0.95f) {
                    val safe = abs(shipVy) < 150f && abs(shipVx) < 105f && abs(shipAngle) < 0.46f
                    hint = if (safe) SafeLandingHint.SAFE else SafeLandingHint.TOO_FAST
                }
            }
        }
        safeLandingHint = hint
        val gearTarget = if (nearPad || landed) 1f else 0f
        gearDeploy += (gearTarget - gearDeploy) * min(1f, 10f * dt)

        // Collect Star Crystals
        for (cr in geom.crystals) {
            if (!cr.collected) {
                val dx = shipX - cr.x
                val dy = shipY - cr.y
                if (dx * dx + dy * dy < 42f * 42f) {
                    cr.collected = true
                    crystalsGot += 1
                    fuel = min(100f, fuel + 22f)
                    spawnParticles(cr.x, cr.y, 0f, 25f, 0xFFFFD43B, 14, 7f)
                    popups.add(ComicPopup(cr.x, cr.y + 18f, "★", 0xFFFFD43B))
                    setMika(MikaMood.WIN, "Juhu! Sternenkern $crystalsGot/${geom.crystals.size}!", 2.0f)
                    callbacks.onStarCollected(crystalsGot)
                }
            }
        }

        // Landing Pad Collisions
        for (pad in geom.pads) {
            val padTop = pad.y + 10f
            val halfW = pad.width * 0.52f
            if (abs(shipX - pad.x) <= halfW && shipY - shipRadius <= padTop && shipY > pad.y - 14f) {
                if (shipVy <= 15f) {
                    val safeSpeed = abs(shipVy) < 155f && abs(shipVx) < 110f
                    val safeAngle = abs(shipAngle) < 0.48f
                    if (safeSpeed && safeAngle) {
                        shipY = padTop + shipRadius
                        shipVx = 0f
                        shipVy = 0f
                        shipAngle = 0f
                        landed = true
                        nozzleL = false
                        nozzleR = false

                        if (pad.kind == PadKind.GOAL) {
                            val stars = max(
                                1,
                                min(
                                    3,
                                    (if (crystalsGot >= 2) 1 else 0) +
                                        (if (crystalsGot >= 3) 1 else 0) +
                                        (if (hearts >= 2) 1 else 0)
                                )
                            )
                            lastRunWon = true
                            earnedStars = stars
                            resultReason = ""
                            screen = ScreenMode.RESULT
                            callbacks.onCaveCompleted(caveIndex, stars, crystalsGot, flightTimeSec)
                            return
                        } else if (pad.kind == PadKind.REFUEL && fuel < 99f) {
                            fuel = 100f
                            setMika(MikaMood.WIN, "Super Zwischenlandung! 100% Energie!", 2.2f)
                            callbacks.onRefueled()
                        }
                    } else {
                        shipY = padTop + shipRadius + 2f
                        shipVy = max(75f, abs(shipVy) * 0.52f)
                        handleBump(145f, "Zu schnell! Sanft landen!")
                    }
                }
            }
        }

        // Wall Segment Collisions
        for (seg in geom.segments) {
            val minY = min(seg.a.y, seg.b.y) - 35f
            val maxY = max(seg.a.y, seg.b.y) + 35f
            if (shipY < minY || shipY > maxY) continue

            val cp = closestPointOnSegment(shipX, shipY, seg.a.x, seg.a.y, seg.b.x, seg.b.y)
            val dx = shipX - cp.x
            val dy = shipY - cp.y
            val distSq = dx * dx + dy * dy
            if (distSq < shipRadius * shipRadius) {
                val dist = max(0.001f, sqrt(distSq))
                val nx = dx / dist
                val ny = dy / dist
                val pen = shipRadius - dist

                shipX += nx * (pen + 1.2f)
                shipY += ny * (pen + 1.2f)

                val vn = shipVx * nx + shipVy * ny
                if (vn < 0f) {
                    val impactSpeed = -vn
                    shipVx -= 1.52f * vn * nx
                    shipVy -= 1.52f * vn * ny
                    handleBump(impactSpeed, null)
                }
            }
        }

        if (!tuning.kidsMode && fuel <= 0f && shipVy < -30f && shipY > 90f && mikaHoldSec <= 0f) {
            setMika(MikaMood.OOPS, "Energie leer! Vorsichtig gleiten!", 1.4f)
        }

        stepParticles(dt)
    }

    private fun handleBump(impactSpeed: Float, customMsg: String?) {
        if (impactSpeed > 135f && invulnSec <= 0f) {
            invulnSec = 1.25f
            shake = 7f
            spawnParticles(shipX, shipY, 0f, 0f, 0xFFFFA8A8, 10, 6f)
            if (!tuning.kidsMode) {
                hearts = max(0, hearts - 1)
            }
            setMika(MikaMood.OOPS, customMsg ?: "Autsch! Vorsicht an den Felsen!", 1.8f)
            callbacks.onHardBump(hearts)

            if (hearts <= 0 && !tuning.kidsMode) {
                lastRunWon = false
                earnedStars = 0
                resultReason = "„Unser Schutzschild braucht eine kurze Pause – probieren wir die Höhle gleich nochmal!“"
                nozzleL = false
                nozzleR = false
                screen = ScreenMode.RESULT
                callbacks.onCaveFailed(resultReason)
            }
        } else if (impactSpeed > 42f) {
            shake = 3f
            if (customMsg != null) {
                setMika(MikaMood.OOPS, customMsg, 1.5f)
            }
            callbacks.onSoftBounce()
        }
    }

    private fun spawnWingExhaust(sideSign: Int, boostMode: Boolean) {
        val cosA = cos(shipAngle)
        val sinA = sin(shipAngle)
        val localX = sideSign * 11.5f
        val localDown = 17.5f
        val wx = shipX + localX * cosA - localDown * sinA
        val wy = shipY - localX * sinA - localDown * cosA

        val color = if (boostMode) {
            if (rng.nextFloat() < 0.45f) 0xFF74C0FC else 0xFFFFD43B
        } else {
            if (rng.nextFloat() < 0.55f) 0xFFFFD43B else 0xFFFF6B4A
        }

        spawnParticles(
            x = wx,
            y = wy,
            vx = shipVx * 0.2f - sinA * 125f,
            vy = shipVy * 0.2f - cosA * 125f,
            colorHex = color,
            count = 1,
            size = if (boostMode) 6.2f else 5.0f
        )
    }

    private fun spawnParticles(
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        colorHex: Long,
        count: Int,
        size: Float
    ) {
        repeat(count) {
            if (particles.size < 160) {
                particles.add(
                    ExhaustParticle(
                        x = x + (rng.nextFloat() - 0.5f) * 8f,
                        y = y + (rng.nextFloat() - 0.5f) * 8f,
                        vx = vx + (rng.nextFloat() - 0.5f) * 65f,
                        vy = vy + (rng.nextFloat() - 0.5f) * 65f,
                        size = size * (0.7f + rng.nextFloat() * 0.6f),
                        colorHex = colorHex,
                        life = 1.0f,
                        decay = 1.7f + rng.nextFloat() * 1.1f,
                        isStar = rng.nextFloat() < 0.28f
                    )
                )
            }
        }
    }

    private fun stepParticles(dt: Float) {
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= p.decay * dt
            if (p.life <= 0f) pIter.remove()
        }

        val popIter = popups.iterator()
        while (popIter.hasNext()) {
            val pop = popIter.next()
            pop.y += 32f * dt
            pop.life -= 1.15f * dt
            if (pop.life <= 0f) popIter.remove()
        }
    }

    companion object {
        fun closestPointOnSegment(
            px: Float,
            py: Float,
            ax: Float,
            ay: Float,
            bx: Float,
            by: Float
        ): Vec2 {
            val abx = bx - ax
            val aby = by - ay
            val lenSq = abx * abx + aby * aby
            if (lenSq < 0.0001f) return Vec2(ax, ay)
            val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
            return Vec2(ax + abx * t, ay + aby * t)
        }
    }
}
