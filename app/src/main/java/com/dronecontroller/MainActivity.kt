package com.dronecontroller

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.dronecontroller.databinding.ActivityMainBinding
import com.dronecontroller.model.FlightMode
import com.dronecontroller.ui.DroneViewModel
import com.dronecontroller.ui.HapticHelper
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val vm: DroneViewModel by viewModels()
    private lateinit var prefs: SharedPreferences
    private lateinit var haptic: HapticHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Plein écran, écran toujours allumé
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = getSharedPreferences("drone_prefs", Context.MODE_PRIVATE)
        haptic = HapticHelper(this)

        // Configurer le lien Haptic -> ViewModel
        vm.onVibrateAction = { action ->
            when (action) {
                "ARM" -> haptic.vibrateArm()
                "DISARM" -> haptic.vibrateDisarm()
                "TAKEOFF" -> haptic.vibrateTakeoff()
                "LAND" -> haptic.vibrateLand()
                "LOW_BATTERY" -> haptic.vibrateLowBattery()
                "DISCONNECT", "ERROR" -> haptic.vibrateConnectionLost()
                "TICK" -> haptic.vibrateTick()
                "CONFIRM" -> haptic.vibrateConfirm()
            }
        }

        setupJoysticks()
        setupButtons()
        setupGauges()
        observeState()

        // Connexion automatique avec la dernière IP enregistrée
        val savedIp = prefs.getString("esp32_ip", "192.168.4.1") ?: "192.168.4.1"
        binding.tvIp.text = savedIp
        vm.connect(savedIp, 4210)
    }

    private fun setupGauges() {
        binding.gaugeBattery.apply {
            label = getString(R.string.gauge_battery)
            unit = getString(R.string.unit_percent)
            arcColor = getColor(R.color.arm_green)
            lowColor = getColor(R.color.alert_red)
            lowThreshold = 0.2f
        }

        binding.gaugeAltitude.apply {
            label = getString(R.string.gauge_altitude)
            unit = getString(R.string.unit_meters)
            arcColor = getColor(R.color.accent_yellow)
            lowColor = getColor(R.color.accent_yellow) // Pas de changement de couleur
        }

        binding.gaugeSpeed.apply {
            label = getString(R.string.gauge_speed)
            unit = getString(R.string.unit_kmh)
            arcColor = getColor(R.color.accent_cyan)
            lowColor = getColor(R.color.accent_cyan)
        }

        binding.gaugeSignal.apply {
            label = getString(R.string.gauge_signal)
            unit = getString(R.string.unit_percent)
            arcColor = getColor(R.color.accent_blue)
            lowColor = getColor(R.color.alert_red)
            lowThreshold = 0.3f
        }
    }

    private fun setupJoysticks() {
        // Joystick gauche : throttle (vertical) + yaw (horizontal)
        binding.joystickLeft.apply {
            onMove = { x, y -> vm.onLeftJoystick(x, y) }
            onRelease = { vm.onLeftJoystickRelease() }
        }

        // Joystick droit : roll (horizontal) + pitch (vertical)
        binding.joystickRight.apply {
            onMove = { x, y -> vm.onRightJoystick(x, y) }
            onRelease = { vm.onRightJoystickRelease() }
        }
    }

    private fun setupButtons() {
        binding.btnArm.setOnClickListener {
            if (!vm.state.value.isArmed) vm.arm()
        }

        binding.btnDisarm.setOnClickListener {
            vm.disarm()
        }

        binding.btnTakeoff.setOnClickListener {
            vm.takeoff()
        }

        binding.btnLand.setOnClickListener {
            vm.land()
        }

        binding.btnMode.setOnClickListener {
            vm.toggleMode()
        }

        binding.tvIp.setOnClickListener {
            showIpDialog()
            haptic.vibrateConfirm()
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            vm.state.collectLatest { state ->
                // Indicateur de connexion
                binding.indicatorConnection.setBackgroundResource(
                    if (state.isConnected) R.drawable.bg_connected else R.drawable.bg_disconnected
                )
                binding.tvConnectionStatus.text =
                    if (state.isConnected) getString(R.string.status_connected) else getString(R.string.status_disconnected)

                // Bouton ARM
                binding.btnArm.apply {
                    text = if (state.isArmed) getString(R.string.btn_armed) else getString(R.string.btn_arm)
                    setBackgroundResource(
                        if (state.isArmed) R.drawable.btn_armed else R.drawable.btn_disarmed
                    )
                }

                // Boutons Takeoff / Land
                binding.btnTakeoff.alpha = if (state.isArmed) 1f else 0.5f
                binding.btnLand.alpha = if (state.isArmed) 1f else 0.5f

                // Mode de vol
                binding.btnMode.text = state.mode.toString()
                binding.btnMode.alpha = if (state.mode == FlightMode.STABILIZED) 1f else 0.6f

                // Jauges
                binding.gaugeBattery.setGaugeValue(state.batteryPercent.toFloat(), 0f, 100f, state.batteryDisplay())
                binding.gaugeAltitude.setGaugeValue(state.altitudeM, 0f, 50f, state.altitudeDisplay())
                binding.gaugeSpeed.setGaugeValue(state.speedKmh, 0f, 60f, state.speedDisplay())
                binding.gaugeSignal.setGaugeValue(state.signalStrength.toFloat(), 0f, 100f, state.signalDisplay())

                // Barre inférieure
                binding.tvValues.text = "T:${state.throttle}  R:${state.roll}  P:${state.pitch}  Y:${state.yaw}"
                binding.tvDistance.text = state.distanceDisplay() + getString(R.string.unit_meters)
                binding.tvTemp.text = state.temperatureDisplay()
                binding.tvVoltage.text = state.voltageDisplay()
                binding.tvFlightTime.text = state.formattedFlightTime()

                // Graphique & Boussole
                binding.graphView.setData(state.speedHistory, state.altitudeHistory, state.historyTimestamps)
                binding.compassView.setHeading(state.heading)
            }
        }
    }

    private fun showIpDialog() {
        val input = android.widget.EditText(this).apply {
            setText(prefs.getString("esp32_ip", "192.168.4.1"))
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            setTextColor(android.graphics.Color.BLACK)
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.dialog_ip_title))
            .setView(input)
            .setPositiveButton(getString(R.string.dialog_connect)) { _, _ ->
                val ip = input.text.toString().trim()
                if (ip.isNotEmpty()) {
                    prefs.edit().putString("esp32_ip", ip).apply()
                    binding.tvIp.text = ip
                    vm.disconnect()
                    vm.connect(ip, 4210)
                }
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .show()
    }
}
