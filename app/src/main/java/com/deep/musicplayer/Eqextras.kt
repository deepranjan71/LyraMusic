package com.deep.musicplayer

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings

/**
 * Bands: 20, 50, 100, 250, 500, 1K, 2K, 5K, 10K, 20K   (dB, -15..+15)
 * Args : name, brand, bandLevels, bassBoost (0..1000), virtualizer (0..1000)
 *
 * Headphone curves are approximate "flavour" tunings, not measured AutoEq data.
 */
val extraAutoEqProfiles: List<AutoEqProfile> = listOf(

    // ── Spatial / cinematic (Dolby- & Dirac-style feel, no licensed tech) ──
    AutoEqProfile("Cinematic Surround", "Spatial", listOf(5, 4, 2, 0, -1, 1, 2, 4, 5, 4), 500, 850),
    AutoEqProfile("Wide Stage", "Spatial", listOf(2, 1, 0, -1, 0, 1, 2, 3, 4, 4), 200, 950),
    AutoEqProfile("Studio Clarity", "Spatial", listOf(0, 0, -1, -1, 0, 1, 3, 4, 3, 2), 0, 350),
    AutoEqProfile("Room Correction Lite", "Spatial", listOf(3, 2, 0, -2, -1, 0, 1, 1, 0, -1), 100, 300),
    AutoEqProfile("Concert Hall", "Spatial", listOf(1, 2, 2, 1, 0, 0, 1, 2, 3, 3), 150, 700),

    // ── More genres ──
    AutoEqProfile("Bollywood / Indian Pop", "Genre", listOf(3, 4, 3, 1, 1, 3, 4, 3, 3, 2), 450, 250),
    AutoEqProfile("Trap / Drill", "Genre", listOf(8, 7, 4, 0, -1, 0, 2, 3, 3, 2), 950, 250),
    AutoEqProfile("Techno / House", "Genre", listOf(6, 5, 3, 0, -1, 1, 3, 4, 4, 4), 750, 350),
    AutoEqProfile("R&B / Soul", "Genre", listOf(4, 5, 4, 2, 0, 0, 1, 2, 3, 2), 550, 200),
    AutoEqProfile("Indie / Alternative", "Genre", listOf(2, 2, 1, 0, 1, 2, 3, 3, 2, 1), 250, 200),
    AutoEqProfile("Acoustic Guitar", "Genre", listOf(2, 2, 1, 2, 3, 2, 2, 3, 3, 2), 150, 100),
    AutoEqProfile("Orchestral Wide", "Genre", listOf(1, 2, 2, 1, 0, 0, 1, 2, 3, 3), 100, 500),

    // ── Situations ──
    AutoEqProfile("Night Mode", "Quiet", listOf(-4, -3, -2, 0, 2, 3, 2, 0, -2, -3), 0, 0),
    AutoEqProfile("Car Ride", "Drive", listOf(6, 5, 3, 1, 0, 1, 3, 5, 4, 3), 650, 300),
    AutoEqProfile("Phone Speaker Boost", "Speaker", listOf(-6, -4, -2, 2, 3, 4, 4, 3, 2, 1), 0, 0),
    AutoEqProfile("Warm & Smooth", "Relax", listOf(3, 3, 2, 1, 0, -1, -2, -3, -4, -5), 300, 150),

    // ── More headphones / earbuds ──
    AutoEqProfile("Galaxy Buds2 Pro", "Samsung", listOf(3, 3, 2, 0, 0, 2, 3, 3, 2, 1), 400, 250),
    AutoEqProfile("boAt Rockerz", "boAt", listOf(5, 4, 3, 1, 0, 1, 3, 4, 3, 2), 600, 200),
    AutoEqProfile("Beats Studio Pro", "Beats", listOf(4, 4, 3, 1, 0, 1, 2, 3, 3, 2), 550, 250),
    AutoEqProfile("JBL Tune 770NC", "JBL", listOf(4, 3, 2, 0, 0, 1, 3, 4, 3, 2), 500, 200),
)

/**
 * Hooks into the device's own spatial audio (which is Dolby Atmos on some phones).
 * An app can't turn it on itself; it can only detect it and open system settings.
 */
object SpatialAudioHelper {

    /** True when the device supports spatial audio AND the user has it switched on. */
    fun isSystemSpatialActive(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) return false // Android 12L+
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val s = am.spatializer
            s.isAvailable && s.isEnabled
        } catch (e: Exception) {
            false
        }
    }

    /** Opens the system Sound settings (where Dolby Atmos / spatial audio lives). */
    fun openSystemSoundSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // no-op if the OEM doesn't handle it
        }
    }
}
