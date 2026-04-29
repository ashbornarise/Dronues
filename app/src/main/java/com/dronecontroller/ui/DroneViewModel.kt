package com.dronecontroller.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dronecontroller.model.DroneState
import com.dronecontroller.model.FlightMode
import com.dronecontroller.network.UdpManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DroneViewModel : ViewModel() {

    private val udp = UdpManager()

    private val _state = MutableStateFlow(DroneState())
    val state: StateFlow<DroneState> = _state.asStateFlow()

    // Inputs bruts des joysticks (mis à jour depuis l'UI thread)
    @Volatile private var rawThrottle: Int = 1000
    @Volatile private var rawRoll: Int = 1500
    @Volatile private var rawPitch: Int = 1500
    @Volatile private var rawYaw: Int = 1500

    private var sendJob: Job? = null
    private var telemetryJob: Job? = null
    private var timerJob: Job? = null

    // Haptic Helper sera injecté ou passé par la vue
    var onVibrateAction: ((String) -> Unit)? = null

    // ---- Connexion ----

    fun connect(ip: String, port: Int) {
        viewModelScope.launch {
            val ok = udp.connect(ip, port)
            _state.value = _state.value.copy(isConnected = ok)
            if (ok) {
                startSendLoop()
                startTelemetryLoop()
            }
        }
    }

    fun disconnect() {
        stopSendLoop()
        stopTelemetryLoop()
        stopTimer()
        udp.disconnect()
        _state.value = _state.value.copy(isConnected = false)
        onVibrateAction?.invoke("DISCONNECT")
    }

    // ---- Inputs joysticks ----

    // Joystick gauche : axe vertical = throttle (y inversé car Y écran vers le bas)
    fun onLeftJoystick(x: Float, y: Float) {
        rawThrottle = mapAxis(-y, 1000, 2000)
        rawYaw = mapAxis(x, 1000, 2000)
        
        // Micro vibration si on passe par le centre (pour le yaw)
        if (x in -0.05f..0.05f) {
            onVibrateAction?.invoke("TICK")
        }
    }

    fun onLeftJoystickRelease() {
        rawThrottle = rawThrottle  // throttle se maintient au relâché
        rawYaw = 1500
    }

    // Joystick droit : roll / pitch
    fun onRightJoystick(x: Float, y: Float) {
        rawRoll = mapAxis(x, 1000, 2000)
        rawPitch = mapAxis(-y, 1000, 2000)
        
        // Micro vibration si on passe par le centre
        if (x in -0.05f..0.05f || y in -0.05f..0.05f) {
            onVibrateAction?.invoke("TICK")
        }
    }

    fun onRightJoystickRelease() {
        rawRoll = 1500
        rawPitch = 1500
    }

    // ---- Commandes ----

    fun arm() {
        if (_state.value.isArmed) return
        if (rawThrottle > 1050) {
            // Refus d'armer si les gaz ne sont pas à 0
            onVibrateAction?.invoke("ERROR")
            return
        }
        viewModelScope.launch {
            udp.sendCommand("ARM")
            _state.value = _state.value.copy(isArmed = true)
            onVibrateAction?.invoke("ARM")
            startTimer()
        }
    }

    fun disarm() {
        if (!_state.value.isArmed) return
        viewModelScope.launch {
            rawThrottle = 1000
            udp.sendCommand("DISARM")
            _state.value = _state.value.copy(isArmed = false)
            onVibrateAction?.invoke("DISARM")
            stopTimer()
        }
    }

    fun takeoff() {
        if (!_state.value.isArmed) return
        viewModelScope.launch {
            udp.sendCommand("TAKEOFF")
            onVibrateAction?.invoke("TAKEOFF")
            // On peut simuler un peu de gaz
            rawThrottle = 1400
        }
    }

    fun land() {
        if (!_state.value.isArmed) return
        viewModelScope.launch {
            udp.sendCommand("LAND")
            onVibrateAction?.invoke("LAND")
        }
    }

    fun reset() {
        rawThrottle = 1000
        rawRoll = 1500
        rawPitch = 1500
        rawYaw = 1500
    }

    fun toggleMode() {
        val next = _state.value.mode.next()
        _state.value = _state.value.copy(mode = next)
        onVibrateAction?.invoke("CONFIRM")
    }

    // ---- Boucles (Envoi & Réception) ----

    private fun startSendLoop() {
        stopSendLoop()
        sendJob = viewModelScope.launch {
            while (isActive) {
                val t = rawThrottle
                val r = rawRoll
                val p = rawPitch
                val y = rawYaw

                val current = _state.value
                val limited = applyModeLimit(current.mode, t, r, p, y)

                val updated = current.copy(
                    throttle = limited[0],
                    roll = limited[1],
                    pitch = limited[2],
                    yaw = limited[3]
                )
                
                // Mettre à jour l'état UI seulement si les commandes ont changé ou périodiquement
                _state.value = updated

                val ok = udp.sendControl(limited[0], limited[1], limited[2], limited[3])
                if (!ok && current.isConnected) {
                    _state.value = updated.copy(isConnected = false)
                    onVibrateAction?.invoke("DISCONNECT")
                }

                delay(25) // ~40 Hz
            }
        }
    }

    private fun startTelemetryLoop() {
        stopTelemetryLoop()
        telemetryJob = viewModelScope.launch {
            while (isActive) {
                val tel = udp.receiveTelemetry()
                if (tel != null) {
                    val current = _state.value
                    
                    // Alerte batterie basse
                    if (tel.batteryPercent in 1..20 && current.batteryPercent > 20) {
                        onVibrateAction?.invoke("LOW_BATTERY")
                    }
                    
                    val sig = udp.computeSignalQuality()
                    val timestamp = System.currentTimeMillis()
                    
                    _state.value = current.copy(
                        batteryPercent = tel.batteryPercent,
                        batteryVoltage = tel.batteryVoltage,
                        altitudeM = tel.altitude,
                        speedKmh = tel.speed,
                        temperatureC = tel.temperature,
                        heading = tel.heading,
                        signalStrength = sig,
                        // Synchronisation optionnelle de l'état ARM
                        isArmed = if (tel.isArmed != current.isArmed) tel.isArmed else current.isArmed
                    ).withNewDataPoint(tel.speed, tel.altitude, timestamp)
                }
                // Si on a rien reçu, on met à jour le signal quand même (qui va baisser)
                else {
                    val current = _state.value
                    val sig = udp.computeSignalQuality()
                    if (sig == 0 && current.signalStrength > 0) {
                        onVibrateAction?.invoke("DISCONNECT")
                    }
                    _state.value = current.copy(signalStrength = sig)
                }
            }
        }
    }

    private fun startTimer() {
        stopTimer()
        timerJob = viewModelScope.launch {
            val startTime = System.currentTimeMillis() - _state.value.flightTimeMs
            while (isActive) {
                _state.value = _state.value.copy(flightTimeMs = System.currentTimeMillis() - startTime)
                delay(1000)
            }
        }
    }

    private fun stopSendLoop() {
        sendJob?.cancel()
        sendJob = null
    }

    private fun stopTelemetryLoop() {
        telemetryJob?.cancel()
        telemetryJob = null
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    // Mode débutant : limite roll/pitch à ±300 µs autour de 1500
    private fun applyModeLimit(
        mode: FlightMode, t: Int, r: Int, p: Int, y: Int
    ): IntArray {
        return if (mode == FlightMode.STABILIZED) {
            intArrayOf(t, r.coerceIn(1200, 1800), p.coerceIn(1200, 1800), y)
        } else {
            intArrayOf(t, r, p, y)
        }
    }

    private fun mapAxis(norm: Float, min: Int, max: Int): Int {
        val clamped = norm.coerceIn(-1f, 1f)
        val mid = (min + max) / 2
        return if (clamped >= 0) {
            mid + ((max - mid) * clamped).toInt()
        } else {
            mid + ((mid - min) * clamped).toInt()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopSendLoop()
        stopTelemetryLoop()
        stopTimer()
        udp.disconnect()
    }
}
