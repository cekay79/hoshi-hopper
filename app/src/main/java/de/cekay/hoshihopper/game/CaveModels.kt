package de.cekay.hoshihopper.game

enum class ThrusterLogic {
    /** Left thumb steers Left (-angle), Right thumb steers Right (+angle), Both = full climb */
    DIRECT,
    /** Left thumb fires Left wing nozzle (pushes left wing up -> tilts Right), Mars:Mars / Lunar physics */
    NOZZLE_PHYSICS
}

enum class MikaMood {
    HAPPY, THRUST, FAST, OOPS, WIN
}

enum class ScreenMode {
    TITLE, PLAYING, PAUSED, RESULT
}

enum class SafeLandingHint {
    NONE, SAFE, TOO_FAST
}

data class FlightTuning(
    val gravityMult: Float = 1.0f,
    val thrustMult: Float = 1.0f,
    val maxTiltDeg: Float = 38f,
    val kidsMode: Boolean = false,
    val thrusterLogic: ThrusterLogic = ThrusterLogic.DIRECT
)

data class CavePalette(
    val bgTopHex: Long,
    val bgBotHex: Long,
    val rockFillHex: Long,
    val rockShadeHex: Long,
    val rockStrokeHex: Long,
    val crystalHex: Long,
    val accentHex: Long
)

data class Vec2(val x: Float, val y: Float)

data class ControlPoint(val y: Float, val centerX: Float, val halfWidth: Float)

data class ThermalUpdraft(val x: Float, val y: Float, val radius: Float, val height: Float)

data class CaveBiome(
    val id: Int,
    val shortName: String,
    val name: String,
    val planet: String,
    val gravityLabel: String,
    val gravity: Float,
    val thrust: Float,
    val height: Float,
    val windX: Float,
    val palette: CavePalette,
    val description: String,
    val path: List<ControlPoint>,
    val crystals: List<Vec2>,
    val refuelPad: Vec2,
    val refuelPadWidth: Float = 92f,
    val updrafts: List<ThermalUpdraft> = emptyList()
)

data class GameHudSnapshot(
    val screen: ScreenMode = ScreenMode.TITLE,
    val caveIndex: Int = 0,
    val starsCollected: Int = 0,
    val totalStars: Int = 3,
    val fuelPct: Int = 100,
    val hearts: Int = 3,
    val mikaMood: MikaMood = MikaMood.HAPPY,
    val mikaSpeech: String = "Beide Daumen = Voller Schub!",
    val flightTimeSec: Float = 0f,
    val lastRunWon: Boolean = false,
    val earnedStars: Int = 0,
    val resultReason: String = "",
    val safeLandingHint: SafeLandingHint = SafeLandingHint.NONE,
    val hasFlownOnce: Boolean = false,
    val tuning: FlightTuning = FlightTuning()
)

object CaveCatalog {
    val caves: List<CaveBiome> = listOf(
        CaveBiome(
            id = 0,
            shortName = "Höhle 1: Kristall",
            name = "Funkel-Kristallgrotte",
            planet = "Mond Lumina",
            gravityLabel = "0.45 G • Leicht",
            gravity = 155f,
            thrust = 365f,
            height = 2300f,
            windX = 0f,
            palette = CavePalette(
                bgTopHex = 0xFF163B68,
                bgBotHex = 0xFF0D2342,
                rockFillHex = 0xFF2C6CB0,
                rockShadeHex = 0xFF1D4D82,
                rockStrokeHex = 0xFF13233F,
                crystalHex = 0xFF66D9E8,
                accentHex = 0xFFFFD43B
            ),
            description = "Sanfte Mond-Schwerkraft und breite leuchtende Kristall-Schächte – ideal zum Einfliegen!",
            path = listOf(
                ControlPoint(0f, 0f, 195f),
                ControlPoint(320f, 0f, 160f),
                ControlPoint(680f, -85f, 142f),
                ControlPoint(1060f, 95f, 138f),
                ControlPoint(1450f, -90f, 134f),
                ControlPoint(1840f, 70f, 140f),
                ControlPoint(2150f, 0f, 175f),
                ControlPoint(2340f, 0f, 190f)
            ),
            crystals = listOf(
                Vec2(-75f, 660f),
                Vec2(88f, 1120f),
                Vec2(-70f, 1520f)
            ),
            refuelPad = Vec2(82f, 1030f)
        ),
        CaveBiome(
            id = 1,
            shortName = "Höhle 2: Magma",
            name = "Bernstein-Thermalkamin",
            planet = "Planet Ignis-Pop",
            gravityLabel = "0.72 G • Mittel",
            gravity = 205f,
            thrust = 415f,
            height = 2650f,
            windX = 0f,
            palette = CavePalette(
                bgTopHex = 0xFF4A1F2C,
                bgBotHex = 0xFF2B121E,
                rockFillHex = 0xFFB84A39,
                rockShadeHex = 0xFF8C3227,
                rockStrokeHex = 0xFF241321,
                crystalHex = 0xFFFFD43B,
                accentHex = 0xFFFF922B
            ),
            description = "Stärkere Anziehung, aber warme Aufwind-Blasen tragen dein Schiff nach oben!",
            path = listOf(
                ControlPoint(0f, 0f, 190f),
                ControlPoint(360f, 75f, 145f),
                ControlPoint(760f, -105f, 128f),
                ControlPoint(1160f, 15f, 150f),
                ControlPoint(1560f, 110f, 125f),
                ControlPoint(1980f, -95f, 126f),
                ControlPoint(2380f, 10f, 155f),
                ControlPoint(2680f, 0f, 185f)
            ),
            crystals = listOf(
                Vec2(-95f, 760f),
                Vec2(102f, 1560f),
                Vec2(-82f, 2000f)
            ),
            refuelPad = Vec2(10f, 1140f),
            updrafts = listOf(
                ThermalUpdraft(-90f, 580f, 65f, 320f),
                ThermalUpdraft(-75f, 1820f, 65f, 320f)
            )
        ),
        CaveBiome(
            id = 2,
            shortName = "Höhle 3: Wolken",
            name = "Smaragd-Wasserfallschlucht",
            planet = "Riese Zephyr",
            gravityLabel = "0.95 G • Knifflig",
            gravity = 245f,
            thrust = 465f,
            height = 2850f,
            windX = 34f,
            palette = CavePalette(
                bgTopHex = 0xFF13404A,
                bgBotHex = 0xFF0B2630,
                rockFillHex = 0xFF2B8A78,
                rockShadeHex = 0xFF1D6659,
                rockStrokeHex = 0xFF11252E,
                crystalHex = 0xFF74C0FC,
                accentHex = 0xFF63E6BE
            ),
            description = "Hohe Schwerkraft und sanfte Seitenwinde in verwinkelten Smaragd-Kaminen!",
            path = listOf(
                ControlPoint(0f, 0f, 185f),
                ControlPoint(380f, -95f, 136f),
                ControlPoint(820f, 105f, 122f),
                ControlPoint(1260f, -110f, 122f),
                ControlPoint(1680f, 0f, 148f),
                ControlPoint(2100f, 105f, 118f),
                ControlPoint(2500f, -75f, 128f),
                ControlPoint(2860f, 0f, 185f)
            ),
            crystals = listOf(
                Vec2(96f, 820f),
                Vec2(-102f, 1270f),
                Vec2(95f, 2110f)
            ),
            refuelPad = Vec2(0f, 1650f),
            updrafts = listOf(
                ThermalUpdraft(80f, 1920f, 62f, 280f)
            )
        )
    )
}
