package de.cekay.hoshihopper.game

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.glutils.PixmapTextureData
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.utils.BufferUtils
import com.badlogic.gdx.utils.Disposable
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** GL-thread only. World and sprite coordinates use the flight model's top-left origin. */
class NadirRenderer : Disposable {
    private val batch = SpriteBatch()
    private val maxSize = BufferUtils.newIntBuffer(1).also {
        Gdx.gl.glGetIntegerv(GL20.GL_MAX_TEXTURE_SIZE, it)
    }.get(0)
    private val shared = Textures(maxSize)
    private val scenery = Textures(maxSize)
    private val ship = shared.image("ship.png")
    private val plume = shared.strip("plume.png", 384, 48)
    private val pad = shared.strip("pad.png", 3072, 384)
    private val blast = shared.strip("blast.png", 3072, 256)
    private val lights = shared.retain(lightMap(), linear = true)
    private val glow = region(lights, 1, 1, 126, 126)
    private val horizontal = region(lights, 0, 129, 128, 2)
    private val vertical = region(lights, 129, 0, 2, 128)
    private val white = region(lights, 133, 133, 2, 2)
    private val tints = arrayOf("03112555", "04102d52", "1a07134a", "110b284d").map { Color.valueOf(it) }
    private val dust = Color()
    private var current = -1
    private lateinit var panorama: TextureRegion
    private var rocks: List<TextureRegion> = emptyList()

    private val projection = Matrix4()
    private var screenWidth = 0
    private var screenHeight = 0
    private var width = 0f
    private var marginX = 0f
    private var marginY = 0f

    private fun resize() {
        val w = Gdx.graphics.width.coerceAtLeast(1)
        val h = Gdx.graphics.height.coerceAtLeast(1)
        if (w == screenWidth && h == screenHeight) return
        screenWidth = w
        screenHeight = h
        // Preserve the full tunnel height and the preview's look-ahead on both Fold displays.
        width = (540f * w / h).coerceIn(760f, 1323f)
        val scale = min(w / width, h / 540f)
        marginX = max(0f, (w / scale - width) / 2)
        marginY = max(0f, (h / scale - 540f) / 2)
        batch.projectionMatrix = projection.setToOrtho2D(-marginX, 540f + marginY, w / scale, -h / scale)
    }

    fun unloadSector() {
        scenery.dispose()
        rocks = emptyList()
        current = -1
    }

    override fun dispose() {
        unloadSector()
        shared.dispose()
        batch.dispose()
    }

    fun draw(
        engine: CavePhysicsEngine, left: Boolean, right: Boolean, time: Float,
        ready: Boolean, crashAge: Float = -1f
    ) {
        val sector = engine.sector
        val s = engine.state
        if (current != engine.index) {
            unloadSector()
            val n = engine.index + 1
            panorama = scenery.image("bg$n.jpg")
            rocks = scenery.strip("fg$n.png", sector.width.toInt())
            dust.set((sector.dust.toInt() shl 8) or 255)
            current = engine.index
        }
        resize()
        val travel = sector.width.toFloat() - width
        val camera = (s.x.toFloat() - width * .348f).coerceIn(0f, travel)
        Gdx.gl.glClearColor(.012f, .035f, .078f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        batch.begin()
        val aspect = panorama.regionWidth.toFloat() / panorama.regionHeight
        val bw = max(540f * aspect, width * 1.12f)
        batch.color = Color.WHITE
        batch.draw(panorama, (width - bw) * camera / travel, (540f - bw / aspect) / 2, bw, bw / aspect)
        batch.color = tints[current]
        batch.draw(white, 0f, 0f, width, 540f)
        particles(camera, time)
        batch.color = Color.WHITE
        var start = -camera
        for (i in rocks.indices) {
            val tile = rocks[i]
            if (start < width && start + tile.regionWidth > 0) batch.draw(tile, start, 0f)
            start += tile.regionWidth
        }
        batch.setColor(.004f, .02f, .063f, .855f)
        if (camera < 95f) batch.draw(horizontal, -camera, 0f, 95f, 540f)
        if (travel - camera < 95f) batch.draw(horizontal, sector.width.toFloat() - camera, 0f, -95f, 540f)
        for (i in sector.checks.indices) {
            val point = sector.checks[i]
            val x = point.x.toFloat() - camera
            if (x > -27 && x < width + 27) beacon(x, point.y.toFloat(), i < s.checkpoint, time)
        }
        val goal = sector.goal.x.toFloat() - camera
        if (goal < width + 110) dock(goal, sector.goal.y.toFloat(), time, s.status == FlightStatus.LANDED)
        val x = s.x.toFloat() - camera
        val y = s.y.toFloat()
        if (crashAge >= 0f) {
            batch.setColor(1f, .54f, .21f, max(0f, 1f - 2f * crashAge))
            halo(x, y, 110f)
            val frame = (crashAge * 20).toInt()
            batch.color = Color.WHITE
            if (frame < blast.size) batch.draw(blast[frame], x - 64, y - 64, 128f, 128f)
        } else {
            val bob = if (ready) 3 * sin(time * 2.7f) else 0f
            kestrel(x, y + bob, s.angle.toFloat(), left, right, time)
        }
        // Mask the overscan of the parallax panorama before shading the Compose HUD.
        batch.setColor(.012f, .035f, .078f, 1f)
        if (marginY > 0) {
            batch.draw(white, 0f, -marginY, width, marginY)
            batch.draw(white, 0f, 540f, width, marginY)
        }
        if (marginX > 0) {
            batch.draw(white, -marginX, 0f, marginX, 540f)
            batch.draw(white, width, 0f, marginX, 540f)
        }
        batch.setColor(.008f, .027f, .075f, .95f)
        batch.draw(vertical, 0f, -marginY, width, 98f)
        batch.draw(vertical, 0f, 540f + marginY, width, -102f)
        batch.end()
    }

    private fun particles(camera: Float, time: Float) {
        for (i in 0 until 72) {
            val drift = if (current == 1) 10 else -(6 + i % 13)
            val pos = i * 153.7f - camera * (.42f + .04f * (i % 11)) + 13 * sin(.63f * time + i)
            val x = (pos % width + width) % width
            val y = ((41 * i + drift * time) % 540 + 540) % 540
            val alpha = .36f + .31f * sin(time * 1.84f + i)
            if (i % 6 == 0) {
                batch.setColor(dust.r, dust.g, dust.b, alpha * .6f)
                halo(x, y, 6f)
            }
            batch.setColor(dust.r, dust.g, dust.b, alpha)
            batch.draw(white, x, y, if (i % 3 == 0) 2f else 1f, 1f + i % 2)
        }
    }

    private fun kestrel(x: Float, y: Float, angle: Float, left: Boolean, right: Boolean, time: Float) {
        val degrees = angle * MathUtils.radiansToDegrees
        batch.setColor(0f, 0f, .08f, .68f)
        halo(x, y + 2, 41f)
        batch.color = Color.WHITE
        batch.draw(ship, x - 32, y - 24, 32f, 24f, 64f, 48f, 1f, 1f, degrees)
        val c = cos(angle)
        val s = sin(angle)
        for (i in 0..1) {
            if (i == 0 && !left || i == 1 && !right) continue
            val arm = if (i == 0) -24.5f else 24.5f
            val nx = x + arm * c - 19 * s
            val ny = y + arm * s + 19 * c
            batch.setColor(1f, .48f, .07f, .54f)
            halo(nx - 8 * s, ny + 8 * c, 25f)
            batch.setColor(1f, .79f, .27f, .9f)
            halo(nx, ny, 12f)
            batch.color = Color.WHITE
            val frame = ((time * 24).toInt() + 3 * i) % plume.size
            batch.draw(plume[frame], nx - 12, ny, 12f, 0f, 24f, 48f, 1f, 1f, degrees)
        }
    }

    private fun beacon(x: Float, y: Float, done: Boolean, time: Float) {
        val r = if (done) .46f else 1f
        val g = if (done) .96f else .95f
        val b = if (done) .90f else .68f
        val a = if (done) .52f else 1f
        batch.setColor(r, g, b, a * .21f)
        halo(x, y, 27f)
        val radius = 19 * (1f + .07f * sin(time * 3))
        batch.setColor(r, g, b, a)
        for (i in 0 until 15) {
            val deg = 24f * i
            val dx = MathUtils.cosDeg(deg) * radius
            val dy = MathUtils.sinDeg(deg) * radius
            batch.draw(white, x + dx - 1.5f, y + dy - .65f, 1.5f, .65f, 3f, 1.3f, 1f, 1f, deg + 90)
        }
        batch.setColor(.027f, .082f, .169f, a)
        diamond(x, y, 5f)
        batch.setColor(r, g, b, a)
        diamond(x, y, 2f)
        if (done) {
            line(x - 5, y, x - 1, y + 4, 2f)
            line(x - 1, y + 4, x + 5, y - 4, 2f)
        } else batch.draw(white, x - 2, y - 2, 4f, 4f)
    }

    private fun diamond(x: Float, y: Float, w: Float) {
        line(x, y - 12, x + 10, y, w)
        line(x + 10, y, x, y + 12, w)
        line(x, y + 12, x - 10, y, w)
        line(x - 10, y, x, y - 12, w)
    }

    private fun dock(x: Float, y: Float, time: Float, landed: Boolean) {
        batch.setColor(.19f, 1f, .78f, if (landed) .55f else .325f)
        batch.draw(vertical, x - 74, y, 148f, -95f)
        batch.color = Color.WHITE
        batch.draw(pad[(time * 12).toInt() % pad.size], x - 96, y - 24, 192f, 60f)
        batch.setColor(.35f, 1f, .675f, .62f)
        halo(x - 81, y - 12, 28f)
        halo(x + 81, y - 12, 28f)
        if (landed) return
        for (i in 0..1) {
            val h = y - 80 + 13 * i
            batch.setColor(.68f, 1f, .81f, .5f + .4f * sin(time * 5 - i))
            line(x - 12, h, x, h + 7, 3f)
            line(x, h + 7, x + 12, h, 3f)
        }
    }

    private fun line(x: Float, y: Float, x2: Float, y2: Float, stroke: Float) {
        val dx = x2 - x
        val dy = y2 - y
        val angle = MathUtils.atan2(dy, dx) * MathUtils.radiansToDegrees
        val half = stroke / 2
        batch.draw(white, x - half, y - half, half, half, sqrt(dx * dx + dy * dy) + stroke, stroke, 1f, 1f, angle)
    }

    private fun halo(x: Float, y: Float, radius: Float) =
        batch.draw(glow, x - radius, y - radius, radius * 2, radius * 2)
}

/** A single small atlas for the radial lights, two ramps and solid lines, tinted per draw. */
private fun lightMap(): Pixmap {
    val map = Pixmap(136, 136, Pixmap.Format.RGBA8888)
    map.setBlending(Pixmap.Blending.None)
    map.setColor(Color.WHITE)
    map.fill()
    for (i in 0 until 128) {
        val ramp = -256 or (255 - i * 255 / 127)
        for (j in 128..131) {
            map.drawPixel(i, j, ramp)
            map.drawPixel(j, i, ramp)
        }
        for (j in 0 until 128) {
            val dx = (i - 63.5f) / 63.5f
            val dy = (j - 63.5f) / 63.5f
            val alpha = max(0f, 1f - sqrt(dx * dx + dy * dy))
            map.drawPixel(i, j, -256 or (255 * alpha).toInt())
        }
    }
    return map
}

private fun region(texture: Texture, x: Int, y: Int, w: Int, h: Int) =
    TextureRegion(texture, x, y, w, h).apply { flip(false, true) }

/** File-backed textures normally reload themselves on context loss. Retain pixel data only for
 * dynamically generated textures and the pieces of oversized strips on older GLES devices. */
private class Textures(private val maxSize: Int) : Disposable {
    private val textures = mutableListOf<Texture>()
    private val retained = mutableListOf<Pixmap>()

    private fun track(texture: Texture, linear: Boolean): Texture {
        val filter = if (linear) Texture.TextureFilter.Linear else Texture.TextureFilter.Nearest
        texture.setFilter(filter, filter)
        textures.add(texture)
        return texture
    }

    fun retain(pixels: Pixmap, linear: Boolean): Texture {
        retained.add(pixels)
        return track(Texture(PixmapTextureData(pixels, pixels.format, false, false, true)), linear)
    }

    fun image(file: String): TextureRegion {
        val handle = Gdx.files.internal("nadir/$file")
        val texture = if (maxSize < 2048 && file.endsWith(".jpg")) {
            // Only panoramas can be resized. The foreground must stay at collision scale.
            val src = Pixmap(handle)
            try {
                val scaled = Pixmap(maxSize, maxSize * src.height / src.width, src.format)
                scaled.drawPixmap(src, 0, 0, src.width, src.height, 0, 0, scaled.width, scaled.height)
                retain(scaled, linear = true)
            } finally {
                src.dispose()
            }
        } else track(Texture(handle), linear = true)
        return region(texture, 0, 0, texture.width, texture.height)
    }

    fun strip(file: String, width: Int, frameWidth: Int = 0): List<TextureRegion> {
        val handle = Gdx.files.internal("nadir/$file")
        val result = mutableListOf<TextureRegion>()
        fun append(texture: Texture) {
            val w = if (frameWidth == 0) texture.width else frameWidth
            for (x in 0 until texture.width step w) result.add(region(texture, x, 0, w, texture.height))
        }
        if (width <= maxSize) {
            append(track(Texture(handle), linear = false))
        } else {
            // Tile at whole frame boundaries, so no plume, landing pad or blast frame is split.
            val span = if (frameWidth == 0) maxSize else maxSize / frameWidth * frameWidth
            val source = Pixmap(handle)
            try {
                for (x in 0 until width step span) {
                    val tile = Pixmap(min(span, width - x), source.height, Pixmap.Format.RGBA8888)
                    tile.setBlending(Pixmap.Blending.None)
                    tile.drawPixmap(source, 0, 0, x, 0, tile.width, tile.height)
                    append(retain(tile, linear = false))
                }
            } finally {
                source.dispose()
            }
        }
        return result
    }

    override fun dispose() {
        textures.forEach { it.dispose() }
        retained.forEach { it.dispose() }
        textures.clear()
        retained.clear()
    }
}
