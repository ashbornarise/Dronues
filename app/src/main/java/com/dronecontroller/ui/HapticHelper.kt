package com.dronecontroller.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Gestionnaire centralisé du retour haptique.
 * Fournit différents patterns de vibration pour chaque événement drone.
 */
class HapticHelper(context: Context) {

    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    /** Double vibration courte — confirmation ARM */
    fun vibrateArm() {
        vibratePattern(longArrayOf(0, 80, 60, 80), -1)
    }

    /** Vibration longue — confirmation DISARM */
    fun vibrateDisarm() {
        vibratePattern(longArrayOf(0, 200), -1)
    }

    /** Vibration courte — décollage */
    fun vibrateTakeoff() {
        vibratePattern(longArrayOf(0, 50, 40, 50, 40, 100), -1)
    }

    /** Vibration descendante — atterrissage */
    fun vibrateLand() {
        vibratePattern(longArrayOf(0, 150, 80, 50), -1)
    }

    /** Pattern d'alerte — batterie faible */
    fun vibrateLowBattery() {
        vibratePattern(longArrayOf(0, 100, 100, 100, 100, 100), -1)
    }

    /** Vibration urgente — perte de connexion */
    fun vibrateConnectionLost() {
        vibratePattern(longArrayOf(0, 300, 150, 300), -1)
    }

    /** Micro-vibration — tick feedback joystick */
    fun vibrateTick() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            vibratePattern(longArrayOf(0, 10), -1)
        }
    }

    /** Vibration de confirmation — action générique */
    fun vibrateConfirm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else {
            vibratePattern(longArrayOf(0, 30), -1)
        }
    }

    private fun vibratePattern(pattern: LongArray, repeat: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, repeat))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, repeat)
        }
    }
}
