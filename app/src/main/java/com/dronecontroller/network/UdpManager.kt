package com.dronecontroller.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * Gestionnaire de communication UDP bidirectionnelle avec l'ESP32.
 * Envoie des commandes JSON et reçoit de la télémétrie JSON.
 */
class UdpManager {

    private var socket: DatagramSocket? = null
    private var targetAddress: InetAddress? = null
    private var targetPort: Int = 4210

    // ── Statistiques pour qualité de signal ──
    @Volatile var packetsReceived: Long = 0L
        private set
    @Volatile var packetsSent: Long = 0L
        private set
    @Volatile var lastReceiveTimeMs: Long = 0L
        private set

    /**
     * Ouvre le socket UDP et résout l'adresse IP de l'ESP32.
     */
    suspend fun connect(ip: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            socket?.close()
            socket = DatagramSocket().apply {
                soTimeout = 1000
            }
            targetAddress = InetAddress.getByName(ip)
            targetPort = port
            packetsReceived = 0
            packetsSent = 0
            // Envoi d'un ping pour vérifier la connectivité
            sendRaw("{\"cmd\":\"PING\"}")
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Envoie un message JSON brut.
     */
    suspend fun send(message: String): Boolean = withContext(Dispatchers.IO) {
        sendRaw(message)
    }

    /**
     * Envoie une commande structurée.
     */
    suspend fun sendCommand(command: String): Boolean = withContext(Dispatchers.IO) {
        sendRaw("{\"cmd\":\"$command\"}")
    }

    /**
     * Envoie les données de contrôle (joysticks).
     */
    suspend fun sendControl(throttle: Int, roll: Int, pitch: Int, yaw: Int): Boolean =
        withContext(Dispatchers.IO) {
            sendRaw("{\"cmd\":\"CTRL\",\"t\":$throttle,\"r\":$roll,\"p\":$pitch,\"y\":$yaw}")
        }

    private fun sendRaw(message: String): Boolean {
        return try {
            val addr = targetAddress ?: return false
            val sock = socket ?: return false
            val data = message.toByteArray(Charsets.UTF_8)
            val packet = DatagramPacket(data, data.size, addr, targetPort)
            sock.send(packet)
            packetsSent++
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Data class pour la télémétrie reçue de l'ESP32.
     */
    data class TelemetryData(
        val batteryPercent: Int = -1,
        val batteryVoltage: Float = -1f,
        val altitude: Float = 0f,
        val speed: Float = 0f,
        val temperature: Float = 25f,
        val heading: Float = 0f,
        val signalStrength: Int = 0,
        val isArmed: Boolean = false
    )

    /**
     * Tente de recevoir un paquet de télémétrie (non-bloquant, timeout 1s).
     * Parse le JSON et retourne les données structurées.
     */
    suspend fun receiveTelemetry(): TelemetryData? = withContext(Dispatchers.IO) {
        try {
            val sock = socket ?: return@withContext null
            val buf = ByteArray(256)
            val packet = DatagramPacket(buf, buf.size)
            sock.receive(packet)
            val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
            lastReceiveTimeMs = System.currentTimeMillis()
            packetsReceived++
            parseTelemetry(raw)
        } catch (e: SocketTimeoutException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Parse un message JSON de télémétrie.
     * Format attendu : {"bat":78,"vbat":11.8,"alt":12.5,"spd":3.2,"tmp":28.5,"hdg":145.0,"sig":95,"arm":1}
     */
    private fun parseTelemetry(raw: String): TelemetryData? {
        return try {
            val json = JSONObject(raw)
            TelemetryData(
                batteryPercent = json.optInt("bat", -1),
                batteryVoltage = json.optDouble("vbat", -1.0).toFloat(),
                altitude = json.optDouble("alt", 0.0).toFloat(),
                speed = json.optDouble("spd", 0.0).toFloat(),
                temperature = json.optDouble("tmp", 25.0).toFloat(),
                heading = json.optDouble("hdg", 0.0).toFloat(),
                signalStrength = json.optInt("sig", 0),
                isArmed = json.optInt("arm", 0) == 1
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Calcule la qualité du signal basée sur les paquets reçus récemment.
     */
    fun computeSignalQuality(): Int {
        val elapsed = System.currentTimeMillis() - lastReceiveTimeMs
        return when {
            elapsed > 3000 -> 0
            elapsed > 2000 -> 20
            elapsed > 1000 -> 50
            elapsed > 500 -> 80
            else -> 100
        }
    }

    fun disconnect() {
        socket?.close()
        socket = null
        targetAddress = null
    }

    val isConnected: Boolean
        get() = socket != null && !socket!!.isClosed && targetAddress != null
}
