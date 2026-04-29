package com.dronecontroller.model

data class DroneState(
    // ── Commandes de vol ──
    val throttle: Int = 1000,
    val roll: Int = 1500,
    val pitch: Int = 1500,
    val yaw: Int = 1500,

    // ── État du drone ──
    val isArmed: Boolean = false,
    val isConnected: Boolean = false,
    val mode: FlightMode = FlightMode.MANUAL,

    // ── Télémétrie ──
    val batteryPercent: Int = -1,
    val batteryVoltage: Float = -1f,
    val altitudeM: Float = 0f,
    val speedKmh: Float = 0f,
    val distanceM: Float = 0f,
    val signalStrength: Int = 0,
    val temperatureC: Float = 25f,
    val windSpeedKmh: Float = 0f,
    val heading: Float = 0f,

    // ── Stockage (simulé) ──
    val internalStorageMb: Int = 1024,
    val cardStorageMb: Int = 4096,

    // ── Temps de vol ──
    val flightTimeMs: Long = 0L,

    // ── Historique pour graphique ──
    val speedHistory: List<Float> = emptyList(),
    val altitudeHistory: List<Float> = emptyList(),
    val historyTimestamps: List<Long> = emptyList()
) {
    /** Format d'envoi UDP : commande de contrôle JSON */
    fun toControlJson(): String =
        "{\"cmd\":\"CTRL\",\"t\":$throttle,\"r\":$roll,\"p\":$pitch,\"y\":$yaw}"

    fun throttlePercent(): Int = ((throttle - 1000) * 100 / 1000).coerceIn(0, 100)

    fun formattedFlightTime(): String {
        val s = (flightTimeMs / 1000).toInt()
        return "%02d:%02d".format(s / 60, s % 60)
    }

    fun batteryDisplay(): String = if (batteryPercent < 0) "--" else "$batteryPercent%"
    fun altitudeDisplay(): String = "%.1f".format(altitudeM)
    fun speedDisplay(): String = "%.1f".format(speedKmh)
    fun distanceDisplay(): String = "%.0f".format(distanceM)
    fun signalDisplay(): String = "$signalStrength%"
    fun temperatureDisplay(): String = "%.0f°C".format(temperatureC)
    fun windDisplay(): String = "%.0f".format(windSpeedKmh)
    fun voltageDisplay(): String = if (batteryVoltage < 0) "--" else "%.1fV".format(batteryVoltage)
    fun headingDisplay(): String = "%.0f°".format(heading)

    fun internalStorageDisplay(): String = "${internalStorageMb}MB"
    fun cardStorageDisplay(): String = "${cardStorageMb}MB"

    /** Ajouter un point de données à l'historique (garde les 300 derniers = ~30s à 10Hz) */
    fun withNewDataPoint(speed: Float, altitude: Float, timestamp: Long): DroneState {
        val maxPoints = 300
        val newSpeeds = (speedHistory + speed).takeLast(maxPoints)
        val newAltitudes = (altitudeHistory + altitude).takeLast(maxPoints)
        val newTimestamps = (historyTimestamps + timestamp).takeLast(maxPoints)
        return copy(
            speedHistory = newSpeeds,
            altitudeHistory = newAltitudes,
            historyTimestamps = newTimestamps
        )
    }
}

enum class FlightMode {
    MANUAL, STABILIZED;
    fun next() = if (this == MANUAL) STABILIZED else MANUAL
    override fun toString() = if (this == MANUAL) "MANUEL" else "STABILISÉ"
}
