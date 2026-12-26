package de.cekay.hoshihopper.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import de.cekay.hoshihopper.audio.AnimeSoundPlayer
import de.cekay.hoshihopper.data.CloudProgressRepository
import de.cekay.hoshihopper.logging.LogLevel
import de.cekay.hoshihopper.logging.RemoteDebugLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class HoshiHopperGdxGame : ApplicationAdapter() {

    private val _hudState = MutableStateFlow(GameHudSnapshot())
    val hudState: StateFlow<GameHudSnapshot> = _hudState.asStateFlow()

    private val engine = CavePhysicsEngine(
        object : SimulationCallbacks {
            override fun onStarCollected(totalGot: Int) {
                AnimeSoundPlayer.playStar()
            }

            override fun onSoftBounce() {
                AnimeSoundPlayer.playBoing()
            }

            override fun onHardBump(remainingHearts: Int) {
                AnimeSoundPlayer.playOuch()
            }

            override fun onRefueled() {
                AnimeSoundPlayer.playStar()
            }

            override fun onCaveCompleted(
                caveIndex: Int,
                earnedStars: Int,
                crystalsGot: Int,
                flightTimeSec: Float
            ) {
                AnimeSoundPlayer.playWin()
                CloudProgressRepository.recordCaveVictory(caveIndex, earnedStars, crystalsGot, flightTimeSec)
                RemoteDebugLogger.log(
                    LogLevel.INFO,
                    "GameWin",
                    "Höhle ${caveIndex + 1} geschafft: $earnedStars★ ($crystalsGot/3 Kerne in ${"%.1f".format(flightTimeSec)}s)"
                )
                publishHud(force = true)
            }

            override fun onCaveFailed(reason: String) {
                AnimeSoundPlayer.logOrNoop()
                publishHud(force = true)
            }
        }
    )

    private lateinit var shapes: ShapeRenderer
    private lateinit var worldCam: OrthographicCamera
    private lateinit var hudCam: OrthographicCamera

    private var camX: Float = 0f
    private var camY: Float = 140f
    private var hudSyncAccum: Float = 0f
    private val rng = Random(7)

    // Active screen-space touch feedback coordinates (in 390pt virtual HUD coordinates)
    private var leftTouchHud: Vec2? = null
    private var rightTouchHud: Vec2? = null
    private var lastInLeft: Boolean = false
    private var lastInRight: Boolean = false

    override fun create() {
        shapes = ShapeRenderer()
        worldCam = OrthographicCamera()
        hudCam = OrthographicCamera()
        updateCameras(Gdx.graphics.width, Gdx.graphics.height)
        publishHud(force = true)
    }

    override fun resize(width: Int, height: Int) {
        updateCameras(width, height)
    }

    private fun updateCameras(width: Int, height: Int) {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        val aspect = h / w
        val virtualW = 390f
        val virtualH = virtualW * aspect
        worldCam.setToOrtho(false, virtualW, virtualH)
        hudCam.setToOrtho(false, virtualW, virtualH)
    }

    // --- Thread-safe UI Commands posted from Jetpack Compose ---

    fun startCaveFlight(caveIdx: Int = engine.caveIndex) {
        postToGl {
            engine.resetCave(caveIdx)
            engine.screen = ScreenMode.PLAYING
            camX = engine.shipX
            camY = engine.shipY + 85f
            publishHud(force = true)
        }
    }

    fun setPaused(paused: Boolean) {
        postToGl {
            if (paused && engine.screen == ScreenMode.PLAYING) {
                engine.screen = ScreenMode.PAUSED
            } else if (!paused && engine.screen == ScreenMode.PAUSED) {
                engine.screen = ScreenMode.PLAYING
            }
            publishHud(force = true)
        }
    }

    fun returnToTitle() {
        postToGl {
            engine.resetCave(engine.caveIndex)
            engine.screen = ScreenMode.TITLE
            publishHud(force = true)
        }
    }

    fun selectCavePreview(caveIdx: Int) {
        postToGl {
            engine.resetCave(caveIdx)
            publishHud(force = true)
        }
    }

    fun updateTuning(transform: (FlightTuning) -> FlightTuning) {
        postToGl {
            val next = transform(engine.tuning)
            engine.tuning = next
            if (next.kidsMode) {
                engine.fuel = 100f
                engine.hearts = 3
            }
            publishHud(force = true)
        }
    }

    fun toggleThrusterLogic() {
        postToGl {
            val nextMode = if (engine.tuning.thrusterLogic == ThrusterLogic.DIRECT) {
                ThrusterLogic.NOZZLE_PHYSICS
            } else {
                ThrusterLogic.DIRECT
            }
            engine.tuning = engine.tuning.copy(thrusterLogic = nextMode)
            val msg = if (nextMode == ThrusterLogic.DIRECT) {
                "Direkt: Links tippen = nach Links!"
            } else {
                "Echt-Düse: Linke Düse schiebt nach Rechts!"
            }
            engine.setMika(MikaMood.HAPPY, msg, 2.2f)
            publishHud(force = true)
        }
    }

    private fun postToGl(block: () -> Unit) {
        val app = Gdx.app
        if (app != null) {
            app.postRunnable(block)
        } else {
            block()
        }
    }

    private fun publishHud(force: Boolean = false) {
        if (force || hudSyncAccum >= 0.05f) {
            hudSyncAccum = 0f
            _hudState.value = engine.snapshot()
        }
    }

    // --- Multi-Touch Polling & 60/120 FPS OpenGL Render Loop ---

    private fun pollMultiTouch(): Pair<Boolean, Boolean> {
        leftTouchHud = null
        rightTouchHud = null
        if (engine.screen != ScreenMode.PLAYING) {
            lastInLeft = false
            lastInRight = false
            return false to false
        }

        val screenW = Gdx.graphics.width.coerceAtLeast(1).toFloat()
        val screenH = Gdx.graphics.height.coerceAtLeast(1).toFloat()
        val hudW = hudCam.viewportWidth
        val hudH = hudCam.viewportHeight

        var hasL = false
        var hasR = false

        for (pointer in 0 until 8) {
            if (Gdx.input.isTouched(pointer)) {
                val rawX = Gdx.input.getX(pointer).toFloat()
                val rawY = Gdx.input.getY(pointer).toFloat() // 0 at top
                val relX = rawX / screenW
                val relYFromTop = rawY / screenH

                // Ignore touches in the very top HUD bar (top 14%) so Pause/Mute/Toggle taps don't fire thrusters
                if (relYFromTop < 0.14f) continue

                val hx = relX * hudW
                val hy = (1f - relYFromTop) * hudH

                // Bottom-center "▲ BEIDE" convenience pill (bottom 11%, middle 24%) triggers BOTH thrusters
                if (relYFromTop > 0.88f && relX in 0.38f..0.62f) {
                    hasL = true
                    hasR = true
                    leftTouchHud = Vec2(hudW * 0.24f, hy)
                    rightTouchHud = Vec2(hudW * 0.76f, hy)
                } else if (relX < 0.5f) {
                    hasL = true
                    leftTouchHud = Vec2(hx, hy)
                } else {
                    hasR = true
                    rightTouchHud = Vec2(hx, hy)
                }
            }
        }

        lastInLeft = hasL
        lastInRight = hasR
        return hasL to hasR
    }

    override fun render() {
        val dt = Gdx.graphics.deltaTime.coerceIn(0.001f, 0.04f)
        val (inL, inR) = pollMultiTouch()
        engine.step(dt, inL, inR)

        hudSyncAccum += dt
        publishHud(force = false)

        val pal = engine.geom.biome.palette
        val vw = worldCam.viewportWidth
        val vh = worldCam.viewportHeight

        // Smooth camera follow (+Y is UP in LibGDX OrthographicCamera!)
        val targetCamX = engine.shipX * 0.55f
        val targetCamY = engine.shipY + if (engine.screen == ScreenMode.TITLE) 35f else 85f
        camX += (targetCamX - camX) * 0.14f
        camY += (targetCamY - camY) * 0.14f

        val shakeX = if (engine.shake > 0f) (rng.nextFloat() - 0.5f) * engine.shake else 0f
        val shakeY = if (engine.shake > 0f) (rng.nextFloat() - 0.5f) * engine.shake else 0f

        // Place ship ~42% from bottom so player sees plenty of cave ahead
        worldCam.position.set(camX - shakeX, camY + vh * 0.08f - shakeY, 0f)
        worldCam.update()

        Gdx.gl.glClearColor(0.05f, 0.12f, 0.24f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        val cBgTop = argbColor(pal.bgTopHex)
        val cBgBot = argbColor(pal.bgBotHex)
        val cRockFill = argbColor(pal.rockFillHex)
        val cRockStroke = argbColor(pal.rockStrokeHex)
        val cCrystal = argbColor(pal.crystalHex)
        val cAccent = argbColor(pal.accentHex)
        val cInk = argbColor(0xFF182542)

        // ================= PASS 1: SCREEN-SPACE BACKGROUND GRADIENT & PARALLAX =================
        hudCam.update()
        shapes.projectionMatrix = hudCam.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.rect(0f, 0f, vw, vh, cBgBot, cBgBot, cBgTop, cBgTop)

        for (i in 0 until 16) {
            val span = vh + 240f
            val rawPy = (i * 210f - camY * 0.35f) % span
            val py = (if (rawPy < 0f) rawPy + span else rawPy) - 120f
            val px = (i * 97f) % vw
            val orbCol = if (i % 2 == 0) cCrystal.cpy() else cAccent.cpy()
            orbCol.a = 0.13f
            shapes.color = orbCol
            shapes.circle(px, py, 14f + (i % 4) * 9f, 20)
        }
        shapes.end()

        // ================= PASS 2: WORLD-SPACE CAVE, PADS, CRYSTALS & CHIBI SHIP =================
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        shapes.projectionMatrix = worldCam.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        val viewBot = worldCam.position.y - vh * 0.6f
        val viewTop = worldCam.position.y + vh * 0.6f

        // 2a. Thermal Updraft Columns
        for (up in engine.geom.biome.updrafts) {
            val cBot = Color(1f, 0.83f, 0.23f, 0.28f)
            val cTop = Color(1f, 0.83f, 0.23f, 0.03f)
            shapes.rect(up.x - up.radius, up.y, up.radius * 2f, up.height, cBot, cBot, cTop, cTop)

            shapes.color = Color(1f, 0.95f, 0.75f, 0.55f)
            for (k in 0 until 4) {
                val off = (engine.timeSec * 90f + k * 80f) % up.height
                val cy = up.y + off
                shapes.rectLine(up.x - 16f, cy - 6f, up.x, cy + 5f, 2.6f)
                shapes.rectLine(up.x, cy + 5f, up.x + 16f, cy - 6f, 2.6f)
            }
        }

        // 2b. Decorative Glowing Wall Crystals
        for (dc in engine.geom.decoCrystals) {
            if (dc.y < viewBot - 60f || dc.y > viewTop + 60f) continue
            val s = dc.size
            val tipX = dc.x + dc.dir * s * 1.4f
            val tipY = dc.y + s * 0.35f
            shapes.color = cRockStroke
            shapes.triangle(dc.x, dc.y - s * 0.62f, tipX + dc.dir * 2.5f, tipY, dc.x, dc.y + s * 0.62f)
            shapes.color = cCrystal
            shapes.triangle(dc.x, dc.y - s * 0.45f, tipX, tipY, dc.x, dc.y + s * 0.45f)
        }

        // 2c. Monotone Convex Trapezoid Strips for Left & Right Cave Walls (Zero concavity glitches!)
        val leftPts = engine.geom.leftPts
        val rightPts = engine.geom.rightPts
        val outerL = camX - vw * 1.6f
        val outerR = camX + vw * 1.6f

        shapes.color = cRockFill
        for (i in 0 until leftPts.size - 1) {
            val l0 = leftPts[i]
            val l1 = leftPts[i + 1]
            if (l1.y >= viewBot - 90f && l0.y <= viewTop + 90f) {
                shapes.triangle(outerL, l0.y, l0.x, l0.y, l1.x, l1.y)
                shapes.triangle(outerL, l0.y, l1.x, l1.y, outerL, l1.y)
            }
            val r0 = rightPts[i]
            val r1 = rightPts[i + 1]
            if (r1.y >= viewBot - 90f && r0.y <= viewTop + 90f) {
                shapes.triangle(r0.x, r0.y, outerR, r0.y, outerR, r1.y)
                shapes.triangle(r0.x, r0.y, outerR, r1.y, r1.x, r1.y)
            }
        }

        // Floor & Ceiling solid caps
        val floorY = leftPts.first().y
        if (floorY >= viewBot - 200f) {
            shapes.rect(outerL, floorY - 500f, outerR - outerL, 500f)
        }
        val ceilY = leftPts.last().y
        if (ceilY <= viewTop + 200f) {
            shapes.rect(outerL, ceilY, outerR - outerL, 500f)
        }

        // Cel-Shaded Thick Ink Outlines along Cave Walls
        shapes.color = cRockStroke
        for (i in 0 until leftPts.size - 1) {
            val l0 = leftPts[i]
            val l1 = leftPts[i + 1]
            if (l1.y >= viewBot - 90f && l0.y <= viewTop + 90f) {
                shapes.rectLine(l0.x, l0.y, l1.x, l1.y, 4.5f)
                shapes.circle(l0.x, l0.y, 2.25f, 8)
            }
            val r0 = rightPts[i]
            val r1 = rightPts[i + 1]
            if (r1.y >= viewBot - 90f && r0.y <= viewTop + 90f) {
                shapes.rectLine(r0.x, r0.y, r1.x, r1.y, 4.5f)
                shapes.circle(r0.x, r0.y, 2.25f, 8)
            }
        }
        shapes.rectLine(leftPts.first().x, floorY, rightPts.first().x, floorY, 4.5f)
        shapes.rectLine(leftPts.last().x, ceilY, rightPts.last().x, ceilY, 4.5f)

        // 2d. Landing Pads (Start, Refuel, Goal)
        for (pad in engine.geom.pads) {
            if (pad.y < viewBot - 110f || pad.y > viewTop + 110f) continue
            val pw = pad.width
            val ph = 15f

            if (pad.kind != PadKind.START) {
                val bBot = if (pad.kind == PadKind.GOAL) Color(1f, 0.83f, 0.23f, 0.28f) else Color(0.22f, 0.85f, 0.66f, 0.24f)
                val bTop = Color(bBot.r, bBot.g, bBot.b, 0f)
                shapes.rect(pad.x - pw * 0.44f, pad.y + ph * 0.5f, pw * 0.88f, 85f, bBot, bBot, bTop, bTop)

                // Floating Anti-Grav Pods underneath platform
                for (off in listOf(-0.3f, 0.3f)) {
                    val podX = pad.x + pw * off
                    val podY = pad.y - ph * 0.55f
                    shapes.color = cInk
                    shapes.circle(podX, podY, 7.5f, 14)
                    shapes.color = argbColor(0xFF74C0FC)
                    shapes.circle(podX, podY, 5.2f, 14)
                }
            }

            // Cel-Shaded Platform Bar
            val padColor = when (pad.kind) {
                PadKind.GOAL -> argbColor(0xFFFFD43B)
                PadKind.REFUEL -> argbColor(0xFF38D9A9)
                PadKind.START -> argbColor(0xFF74C0FC)
            }
            drawCelCapsule(pad.x - pw * 0.5f, pad.y - ph * 0.45f, pw, ph, padColor, cInk, 3f)

            // Blinking Beacon Lights
            val blinkOn = sin(engine.timeSec * 6f) > 0f
            val beaconCol = if (blinkOn) Color.WHITE else argbColor(0xFFFF6B4A)
            for (side in listOf(-0.4f, 0.4f)) {
                val bx = pad.x + pw * side
                val by = pad.y + ph * 0.55f
                shapes.color = cInk
                shapes.circle(bx, by, 5.6f, 12)
                shapes.color = beaconCol
                shapes.circle(bx, by, 3.6f, 12)
            }
        }

        // 2e. Collectible 5-Pointed Star Crystals (Hoshi-Kerne)
        for (cr in engine.geom.crystals) {
            if (cr.collected) continue
            val bob = sin(engine.timeSec * 3.4f + cr.bobOffset) * 6f
            val cy = cr.y + bob
            if (cy < viewBot - 60f || cy > viewTop + 60f) continue

            shapes.color = Color(1f, 0.83f, 0.23f, 0.25f)
            shapes.circle(cr.x, cy, 24f, 20)

            val rot = sin(engine.timeSec * 2f + cr.bobOffset) * 0.18f
            drawFivePointStar(cr.x, cy, 18.5f, 9.5f, rot, cInk)
            drawFivePointStar(cr.x, cy, 15.5f, 7.6f, rot, argbColor(0xFFFFD43B))
            shapes.color = Color.WHITE
            shapes.circle(cr.x - 3f, cy + 3f, 2.5f, 10)
        }

        // 2f. Exhaust & Sparkle Particles
        for (p in engine.particles) {
            val alpha = p.life.coerceIn(0f, 1f)
            val pCol = argbColor(p.colorHex).apply { a = alpha }
            val pInk = cInk.cpy().apply { a = alpha }
            if (p.isStar) {
                drawFivePointStar(p.x, p.y, p.size * 1.18f, p.size * 0.56f, 0f, pInk)
                drawFivePointStar(p.x, p.y, p.size * 0.95f, p.size * 0.45f, 0f, pCol)
            } else {
                val r = p.size * p.life
                shapes.color = pInk
                shapes.circle(p.x, p.y, r + 1.5f, 10)
                shapes.color = pCol
                shapes.circle(p.x, p.y, r, 10)
            }
        }

        // 2g. Chibi Anime Spaceship ("Sternen-Flitzer MK-II" with Twin Wing Nozzles)
        drawChibiSpaceship(cInk)

        shapes.end()

        // ================= PASS 3: HUD-SPACE MINIMAP & 2-FINGER TOUCH ZONES =================
        if (engine.screen == ScreenMode.PLAYING) {
            Gdx.gl.glEnable(GL20.GL_BLEND)
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
            shapes.projectionMatrix = hudCam.combined
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            drawAltitudeMinimap(vw, vh, cInk)
            drawSplitTouchZones(vw, vh, cInk)
            shapes.end()
        }
    }

    private fun drawChibiSpaceship(cInk: Color) {
        val blinkFade = engine.invulnSec > 0f && ((engine.invulnSec * 14f).toInt() % 2 == 0)
        val alpha = if (blinkFade) 0.58f else 1.0f

        val sx = engine.shipX
        val sy = engine.shipY
        // Note: engine.shipAngle > 0 tilts nose RIGHT (+X) while +Y is UP, which is clockwise (-angle in CCW math)
        val cosA = cos(-engine.shipAngle)
        val sinA = sin(-engine.shipAngle)

        fun tx(lx: Float, ly: Float): Float = sx + lx * cosA - ly * sinA
        fun ty(lx: Float, ly: Float): Float = sy + lx * sinA + ly * cosA

        // Protective Bubble Shield Ring right after wall bump
        if (engine.invulnSec > 0f) {
            shapes.color = Color(0.40f, 0.85f, 0.91f, 0.22f)
            shapes.circle(sx, sy, 28f, 24)
        }

        // Extendable Landing Gear Legs (+Y is UP, so below ship is negative ly!)
        if (engine.gearDeploy > 0.05f) {
            val legY = -14f - engine.gearDeploy * 9f
            shapes.color = cInk.cpy().apply { a = alpha }
            shapes.rectLine(tx(-7f, -13f), ty(-7f, -13f), tx(-17f, legY), ty(-17f, legY), 3.2f)
            shapes.rectLine(tx(-22f, legY), ty(-22f, legY), tx(-12f, legY), ty(-12f, legY), 3.2f)

            shapes.rectLine(tx(7f, -13f), ty(7f, -13f), tx(17f, legY), ty(17f, legY), 3.2f)
            shapes.rectLine(tx(12f, legY), ty(12f, legY), tx(22f, legY), ty(22f, legY), 3.2f)
        }

        // Twin Left & Right Wing Thruster Flames
        val twinBoost = engine.nozzleL && engine.nozzleR && engine.screen == ScreenMode.PLAYING
        if (engine.nozzleL) drawWingFlame(-11.5f, twinBoost, alpha, cInk, ::tx, ::ty)
        if (engine.nozzleR) drawWingFlame(11.5f, twinBoost, alpha, cInk, ::tx, ::ty)

        // Side Chibi Wings (Coral Orange #FF6B4A)
        val cCoral = argbColor(0xFFFF6B4A).apply { a = alpha }
        val cCream = argbColor(0xFFFFF9E6).apply { a = alpha }
        val cGold = argbColor(0xFFFFD43B).apply { a = alpha }
        val cSky = argbColor(0xFF74C0FC).apply { a = alpha }
        val cNozzleIdle = argbColor(0xFF495057).apply { a = alpha }
        val ink = cInk.cpy().apply { a = alpha }

        // Left & Right Wings with ink border
        drawCelTriangle(
            tx(-14f, -1f), ty(-14f, -1f),
            tx(-25f, -13f), ty(-25f, -13f),
            tx(-11f, -13f), ty(-11f, -13f),
            cCoral, ink, 2.8f
        )
        drawCelTriangle(
            tx(14f, -1f), ty(14f, -1f),
            tx(25f, -13f), ty(25f, -13f),
            tx(11f, -13f), ty(11f, -13f),
            cCoral, ink, 2.8f
        )

        // Twin Wing Nozzle Bells
        drawLocalBox(-11.5f, -14.2f, 9.6f, 5.5f, if (engine.nozzleL) cGold else cNozzleIdle, ink, ::tx, ::ty)
        drawLocalBox(11.5f, -14.2f, 9.6f, 5.5f, if (engine.nozzleR) cGold else cNozzleIdle, ink, ::tx, ::ty)

        // Piko Star Antenna on Top
        shapes.color = ink
        shapes.rectLine(tx(0f, 18f), ty(0f, 18f), tx(0f, 25f), ty(0f, 25f), 2.8f)
        shapes.circle(tx(0f, 26.5f), ty(0f, 26.5f), 4.6f, 12)
        shapes.color = cGold
        shapes.circle(tx(0f, 26.5f), ty(0f, 26.5f), 2.8f, 12)

        // Round Chibi Capsule Hull
        shapes.color = ink
        shapes.circle(tx(0f, 1f), ty(0f, 1f), 19.2f, 24)
        shapes.color = cCream
        shapes.circle(tx(0f, 1f), ty(0f, 1f), 16.3f, 24)

        // Coral Nose Cap Dome
        drawCelTriangle(
            tx(-12.5f, 10f), ty(-12.5f, 10f),
            tx(12.5f, 10f), ty(12.5f, 10f),
            tx(0f, 19.5f), ty(0f, 19.5f),
            cCoral, ink, 2.4f
        )

        // Big Glossy Sky-Blue Cockpit Window
        val wx = tx(0f, 1f)
        val wy = ty(0f, 1f)
        shapes.color = ink
        shapes.circle(wx, wy, 11.2f, 20)
        shapes.color = cSky
        shapes.circle(wx, wy, 8.8f, 20)

        // Mini Pilot Mika Head Silhouette inside Dome
        shapes.color = argbColor(0xFFFFE8CC).apply { a = alpha }
        shapes.circle(tx(0f, -0.5f), ty(0f, -0.5f), 4.8f, 14)
        shapes.color = cCoral
        shapes.circle(tx(0f, 2.0f), ty(0f, 2.0f), 4.3f, 14)

        // Specular Window Highlight
        shapes.color = Color(1f, 1f, 1f, 0.82f * alpha)
        shapes.circle(tx(-3.4f, 4.4f), ty(-3.4f, 4.4f), 2.3f, 10)
    }

    private fun drawWingFlame(
        nx: Float,
        isBoost: Boolean,
        alpha: Float,
        ink: Color,
        tx: (Float, Float) -> Float,
        ty: (Float, Float) -> Float
    ) {
        val flicker = (if (isBoost) 23f else 18f) + rng.nextFloat() * 9f
        val outerCol = argbColor(if (isBoost) 0xFF4DABF7 else 0xFFFF6B4A).apply { a = alpha }
        val innerCol = argbColor(0xFFFFD43B).apply { a = alpha }

        drawCelTriangle(
            tx(nx - 5.5f, -16f), ty(nx - 5.5f, -16f),
            tx(nx + 5.5f, -16f), ty(nx + 5.5f, -16f),
            tx(nx, -16f - flicker), ty(nx, -16f - flicker),
            outerCol, ink, 2.2f
        )
        shapes.color = innerCol
        shapes.triangle(
            tx(nx - 3f, -16f), ty(nx - 3f, -16f),
            tx(nx + 3f, -16f), ty(nx + 3f, -16f),
            tx(nx, -16f - flicker * 0.62f), ty(nx, -16f - flicker * 0.62f)
        )
    }

    private fun drawAltitudeMinimap(vw: Float, vh: Float, cInk: Color) {
        val caveH = engine.geom.biome.height
        val trackX = vw - 16f
        val trackBot = 86f
        val trackTop = vh - 125f
        val trackH = trackTop - trackBot
        if (trackH < 100f) return

        drawCelCapsule(trackX - 5f, trackBot, 10f, trackH, Color(0.09f, 0.15f, 0.26f, 0.72f), argbColor(0xFFFFF9E6), 2f)

        for (cr in engine.geom.crystals) {
            if (cr.collected) continue
            val t = (cr.y / caveH).coerceIn(0f, 1f)
            shapes.color = argbColor(0xFFFFD43B)
            shapes.circle(trackX, trackBot + t * trackH, 3.4f, 10)
        }

        drawFivePointStar(trackX, trackTop + 5f, 8.2f, 4.2f, 0f, cInk)
        drawFivePointStar(trackX, trackTop + 5f, 6.5f, 3.2f, 0f, argbColor(0xFFFFD43B))

        val shipT = (engine.shipY / caveH).coerceIn(0f, 1f)
        val sy = trackBot + shipT * trackH
        shapes.color = argbColor(0xFFFFF9E6)
        shapes.circle(trackX, sy, 6.8f, 14)
        shapes.color = argbColor(0xFFFF6B4A)
        shapes.circle(trackX, sy, 4.8f, 14)
    }

    private fun drawSplitTouchZones(vw: Float, vh: Float, cInk: Color) {
        val both = lastInLeft && lastInRight

        // Subtle center split guide ticks at bottom
        shapes.color = Color(1f, 0.98f, 0.9f, 0.25f)
        for (k in 0 until 6) {
            shapes.rectLine(vw * 0.5f, 16f + k * 16f, vw * 0.5f, 23f + k * 16f, 2f)
        }

        // Active Thumb Ripple Rings
        val ringFill = if (both) Color(0.45f, 0.75f, 0.99f, 0.26f) else Color(1f, 0.83f, 0.23f, 0.26f)
        for (pt in listOfNotNull(leftTouchHud, rightTouchHud)) {
            shapes.color = ringFill
            shapes.circle(pt.x, pt.y, 28f, 22)
        }

        // Bottom Left / Center Twin-Boost / Right Tactile Indicator Capsules
        val padY = 16f
        val padH = 34f
        val sideW = min(116f, vw * 0.30f)
        val midW = min(88f, vw * 0.23f)

        val colIdle = Color(0.09f, 0.15f, 0.26f, 0.65f)
        val colActive = if (both) argbColor(0xFF74C0FC) else argbColor(0xFFFFD43B)
        val colBoth = argbColor(0xFF38D9A9)

        drawCelCapsule(12f, padY + if (lastInLeft) 2f else 0f, sideW, padH, if (lastInLeft) colActive else colIdle, cInk, 2.5f)
        drawCelCapsule((vw - midW) * 0.5f, padY + if (both) 3f else 0f, midW, padH, if (both) colBoth else colIdle, cInk, 2.5f)
        drawCelCapsule(vw - sideW - 12f, padY + if (lastInRight) 2f else 0f, sideW, padH, if (lastInRight) colActive else colIdle, cInk, 2.5f)
    }

    // --- Vector Shape Helpers ---

    private fun drawCelCapsule(x: Float, y: Float, w: Float, h: Float, fill: Color, stroke: Color, border: Float) {
        val r = h * 0.5f
        val innerR = max(1f, r - border)
        shapes.color = stroke
        shapes.rect(x + r, y, max(0f, w - h), h)
        shapes.circle(x + r, y + r, r, 14)
        shapes.circle(x + w - r, y + r, r, 14)

        shapes.color = fill
        shapes.rect(x + r, y + border, max(0f, w - h), max(1f, h - border * 2f))
        shapes.circle(x + r, y + r, innerR, 14)
        shapes.circle(x + w - r, y + r, innerR, 14)
    }

    private fun drawCelTriangle(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        x3: Float, y3: Float,
        fill: Color,
        stroke: Color,
        strokeWidth: Float
    ) {
        shapes.color = fill
        shapes.triangle(x1, y1, x2, y2, x3, y3)
        shapes.color = stroke
        shapes.rectLine(x1, y1, x2, y2, strokeWidth)
        shapes.rectLine(x2, y2, x3, y3, strokeWidth)
        shapes.rectLine(x3, y3, x1, y1, strokeWidth)
    }

    private fun drawLocalBox(
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        fill: Color,
        stroke: Color,
        tx: (Float, Float) -> Float,
        ty: (Float, Float) -> Float
    ) {
        val hw = w * 0.5f
        val hh = h * 0.5f
        val p1x = tx(cx - hw, cy - hh); val p1y = ty(cx - hw, cy - hh)
        val p2x = tx(cx + hw, cy - hh); val p2y = ty(cx + hw, cy - hh)
        val p3x = tx(cx + hw, cy + hh); val p3y = ty(cx + hw, cy + hh)
        val p4x = tx(cx - hw, cy + hh); val p4y = ty(cx - hw, cy + hh)

        shapes.color = fill
        shapes.triangle(p1x, p1y, p2x, p2y, p3x, p3y)
        shapes.triangle(p1x, p1y, p3x, p3y, p4x, p4y)
        shapes.color = stroke
        shapes.rectLine(p1x, p1y, p2x, p2y, 2.2f)
        shapes.rectLine(p2x, p2y, p3x, p3y, 2.2f)
        shapes.rectLine(p3x, p3y, p4x, p4y, 2.2f)
        shapes.rectLine(p4x, p4y, p1x, p1y, 2.2f)
    }

    private fun drawFivePointStar(
        cx: Float,
        cy: Float,
        outerR: Float,
        innerR: Float,
        rotOffset: Float,
        color: Color
    ) {
        shapes.color = color
        val step = (PI / 5.0).toFloat()
        var angle = (PI / 2.0).toFloat() + rotOffset
        val ptsX = FloatArray(10)
        val ptsY = FloatArray(10)
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            ptsX[i] = cx + cos(angle) * r
            ptsY[i] = cy + sin(angle) * r
            angle += step
        }
        for (i in 0 until 10) {
            val next = (i + 1) % 10
            shapes.triangle(cx, cy, ptsX[i], ptsY[i], ptsX[next], ptsY[next])
        }
    }

    private fun argbColor(argb: Long): Color {
        val a = ((argb ushr 24) and 0xFF) / 255f
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return Color(r, g, b, a)
    }

    override fun dispose() {
        if (::shapes.isInitialized) {
            shapes.dispose()
        }
    }
}

private fun AnimeSoundPlayer.logOrNoop() {
    // Sound already handled by engine hard-bump callback
}
