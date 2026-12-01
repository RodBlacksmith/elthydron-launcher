package com.elthydron.launcher.data

/**
 * One stage of the Grand Tour of Faedhros.
 * At sea your steps go 60% further, because a ship is 60% faster than your feet.
 * Distances are rough until they're measured on the Azgaar map.
 */
data class Leg(val from: String, val to: String, val miles: Int, val bySea: Boolean = false) {
    /** Real steps needed to finish this stage. */
    val steps: Long get() = (miles * VyrStore.STEPS_PER_MILE / (if (bySea) Journey.SEA_SPEED else 1.0)).toLong()
}

/** Where the hero stands right now. */
data class JourneyPosition(
    val lap: Int,
    val index: Int,
    val leg: Leg,
    val milesIntoLeg: Double,
    val fraction: Float,
    val next: Leg,
)

object Journey {
    const val SEA_SPEED = 1.6

    /**
     * From the capital, east to the old capital and over to Dalvenor; the Moonwake's way along the
     * southern coasts to Grentarûn and Khalgrym; its long voyage home to Moram; north to Mîrrhasa;
     * and back across the desert to Kur-Taulë. Then round again.
     */
    val LEGS = listOf(
        Leg("Kur-Taulë", "Numbë", 60),
        Leg("Numbë", "Elenlon", 45),
        Leg("Elenlon", "Archive of Dalvenor", 40, bySea = true),
        Leg("Archive of Dalvenor", "Ayangyn-Zürbekhi", 160, bySea = true),
        Leg("Ayangyn-Zürbekhi", "Brushta-Ral", 90),
        Leg("Brushta-Ral", "Bada-Tsokhi", 70),
        Leg("Bada-Tsokhi", "Strönd-Gyrd", 180, bySea = true),
        Leg("Strönd-Gyrd", "Bakhalönd", 60),
        Leg("Bakhalönd", "Silvariel", 320, bySea = true),
        Leg("Silvariel", "Vaelthyr", 90),
        Leg("Vaelthyr", "Marlworth", 200, bySea = true),
        Leg("Marlworth", "Vaelthyr", 200, bySea = true),
        Leg("Vaelthyr", "Kur-Taulë", 80),
    )

    private val tourSteps: Long = LEGS.sumOf { it.steps }

    /** Works out the stage and how far along it, from every step ever counted. */
    fun at(totalSteps: Long): JourneyPosition {
        val steps = totalSteps.coerceAtLeast(0L)
        val lap = (steps / tourSteps).toInt()
        var left = steps % tourSteps
        for ((i, leg) in LEGS.withIndex()) {
            if (left < leg.steps) {
                val fraction = left.toFloat() / leg.steps
                return JourneyPosition(lap, i, leg, leg.miles * fraction.toDouble(), fraction, LEGS[(i + 1) % LEGS.size])
            }
            left -= leg.steps
        }
        return JourneyPosition(lap, 0, LEGS[0], 0.0, 0f, LEGS[1])
    }
}
