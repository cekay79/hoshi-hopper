package de.cekay.hoshihopper.game

import de.cekay.hoshihopper.game.FlightLimits.DT
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TILT = 32.0 * (PI / 180.0)
private const val HALF_WIDTH = 26.0

/** An edge and its horizontal broad-phase bounds, shared across all retries. */
private class Edge(private val a: Vec2, b: Vec2) {
    val left = minOf(a.x, b.x) - HALF_WIDTH
    val right = maxOf(a.x, b.x) + HALF_WIDTH
    private val dx = b.x - a.x
    private val dy = b.y - a.y
    private val invLengthSquared = 1.0 / (dx * dx + dy * dy)

    fun intersects(x: Double, y: Double, radius: Double): Boolean {
        val rx = x - a.x
        val ry = y - a.y
        val t = ((rx * dx + ry * dy) * invLengthSquared).coerceIn(0.0, 1.0)
        val u = rx - dx * t
        val v = ry - dy * t
        return u * u + v * v <= radius * radius
    }
}

private val walls = CaveCatalog.caves.map { cave ->
    val edges = mutableListOf<Edge>()
    fun append(points: List<Vec2>) {
        for (i in 1 until points.size) edges.add(Edge(points[i - 1], points[i]))
    }
    append(cave.top)
    append(cave.bottom)
    for (island in cave.islands) {
        append(island)
        edges.add(Edge(island.last(), island.first()))
    }
    edges.toTypedArray()
}

/** One flight, from the sector entrance or the last secured beacon. */
class CavePhysicsEngine(val index: Int, checkpoint: Int = 0) {
    val sector = CaveCatalog.caves[index]
    val state: FlightState
    private val edges = walls[index]

    init {
        require(checkpoint in 0..sector.checks.size)
        val p = if (checkpoint == 0) sector.start else sector.checks[checkpoint - 1]
        state = FlightState(p.x, p.y, checkpoint = checkpoint)
    }

    /** Exactly one 1/120 s tick. The two inputs represent the physical nozzles. */
    fun step(left: Boolean, right: Boolean) {
        val s = state
        if (s.status != FlightStatus.FLYING) return
        val direction = when {
            left == right -> 0
            left -> 1
            else -> -1
        }
        val thrust = when {
            direction != 0 -> 206.0
            left -> 365.0
            else -> 0.0
        }

        // Critically damped attitude control. A single tilted nozzle almost cancels gravity.
        s.omega += ((direction * TILT - s.angle) * 81.0 - 18.0 * s.omega) * DT
        s.angle += s.omega * DT
        val sinA = sin(s.angle)
        val cosA = cos(s.angle)
        s.vx += (thrust * sinA - 0.75 * s.vx) * DT
        s.vy += (175.0 - thrust * cosA - 0.85 * s.vy) * DT
        s.x += s.vx * DT
        s.y += s.vy * DT

        if (s.x < HALF_WIDTH || s.x > sector.width - HALF_WIDTH) {
            s.status = FlightStatus.CRASHED
            return
        }

        // Check the landing feet before testing the hull against the floor below the pad.
        val goal = sector.goal
        if (abs(s.x - goal.x) <= FlightLimits.PAD / 2 && s.y >= goal.y - FlightLimits.FEET) {
            if (FlightLimits.canLand(s.vx, s.vy, s.angle)) {
                s.status = FlightStatus.LANDED
                s.y = goal.y - FlightLimits.FEET
                s.vx = 0.0
                s.vy = 0.0
                s.angle = 0.0
                s.omega = 0.0
            } else {
                s.status = FlightStatus.CRASHED
            }
            return
        }

        // The wing circles rotate around the cabin. Transparent sprite corners stay harmless.
        val dx = 14.0 * cosA
        val dy = 14.0 * sinA
        for (edge in edges) {
            if (s.x < edge.left || s.x > edge.right) continue
            if (edge.intersects(s.x, s.y, 18.0) ||
                edge.intersects(s.x - dx, s.y - dy, 12.0) ||
                edge.intersects(s.x + dx, s.y + dy, 12.0)
            ) {
                s.status = FlightStatus.CRASHED
                return
            }
        }

        // Crossing the beacon's X position counts on either route through a fork.
        if (s.checkpoint < sector.checks.size && s.x >= sector.checks[s.checkpoint].x) {
            s.checkpoint++
        }
    }
}
