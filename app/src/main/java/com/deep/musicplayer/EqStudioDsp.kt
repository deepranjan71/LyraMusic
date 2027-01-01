package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class CustomEqPreset(
    val name: String,
    val bandLevels: List<Int>,
    val bassBoost: Int,
    val virtualizer: Int,
    val preampDb: Int,
    val reverbPreset: Int,
)

enum class RoomReverbPreset(val label: String, val presetValue: Short) {
    OFF("Off", PresetReverb.PRESET_NONE),
    SMALL_ROOM("Room", PresetReverb.PRESET_SMALLROOM),
    STUDIO("Studio", PresetReverb.PRESET_MEDIUMROOM),
    HALL("Hall", PresetReverb.PRESET_LARGEHALL),
    PLATE("Plate", PresetReverb.PRESET_PLATE),
}

object EqStudioDsp {
    private const val TAG = "EqStudioDsp"
    private const val PREF_NAME = "lyra_eq_studio_prefs"
    private const val KEY_PREAMP_DB = "preamp_db"
    private const val KEY_REVERB_ORDINAL = "reverb_ordinal"
    private const val KEY_CUSTOM_PRESETS = "custom_presets_json"

    private var prefs: SharedPreferences? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var presetReverb: PresetReverb? = null
    private var attachedSessionId = 0

    var preampDb by mutableIntStateOf(0)
        private set

    var reverb by mutableStateOf(RoomReverbPreset.OFF)
        private set

    var isBypassedForCompare by mutableStateOf(false)
        private set

    val customPresets = mutableStateListOf<CustomEqPreset>()

    fun init(context: Context) {
        if (prefs != null) return
        val preferences = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs = preferences
        preampDb = preferences.getInt(KEY_PREAMP_DB, 0).coerceIn(0, 10)
        reverb = RoomReverbPreset.entries.getOrElse(preferences.getInt(KEY_REVERB_ORDINAL, 0)) {
            RoomReverbPreset.OFF
        }
        loadCustomPresets(preferences)
    }

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        }.onFailure { Log.w(TAG, "LoudnessEnhancer unavailable: ${it.message}") }

        runCatching {
            presetReverb = PresetReverb(0, audioSessionId)
        }.onFailure { Log.w(TAG, "PresetReverb unavailable: ${it.message}") }

        applyHardwareEffects()
    }

    fun setPreamp(db: Int) {
        preampDb = db.coerceIn(0, 10)
        prefs?.edit()?.putInt(KEY_PREAMP_DB, preampDb)?.apply()
        applyHardwareEffects()
    }

    fun setReverbPreset(preset: RoomReverbPreset) {
        reverb = preset
        prefs?.edit()?.putInt(KEY_REVERB_ORDINAL, preset.ordinal)?.apply()
        applyHardwareEffects()
    }

    fun setCompareBypass(bypass: Boolean) {
        isBypassedForCompare = bypass
        EqualizerManager.setCompareBypass(bypass)
        applyHardwareEffects()
    }

    fun syncWithMasterEnable() {
        applyHardwareEffects()
    }

    fun resetExtras() {
        setPreamp(0)
        setReverbPreset(RoomReverbPreset.OFF)
    }

    fun normalizeHeadroom(maxSafePeakDb: Int = 6) {
        val bands = EqualizerManager.bandLevels.toList()
        val peak = bands.maxOrNull() ?: return
        if (peak <= maxSafePeakDb) return

        val shift = peak - maxSafePeakDb
        EqualizerManager.setBands(bands.map { (it - shift).coerceIn(-15, 15) })
        if (preampDb > 4) setPreamp(4)
    }

    fun saveCustomPreset(rawName: String): Boolean {
        val name = rawName.trim()
        if (name.isBlank()) return false
        val preset = CustomEqPreset(
            name = name,
            bandLevels = EqualizerManager.bandLevels.toList(),
            bassBoost = EqualizerManager.bassBoostStrength,
            virtualizer = EqualizerManager.virtualizerStrength,
            preampDb = preampDb,
            reverbPreset = reverb.ordinal,
        )
        customPresets.removeAll { it.name.equals(name, ignoreCase = true) }
        customPresets.add(0, preset)
        persistCustomPresets()
        return true
    }

    fun applyCustomPreset(preset: CustomEqPreset) {
        if (!EqualizerManager.isEnabled) EqualizerManager.toggleEnable(true)
        EqualizerManager.setBands(
            EqualizerManager.bandLevels.indices.map { index ->
                preset.bandLevels.getOrElse(index) { 0 }.coerceIn(-15, 15)
            }
        )
        EqualizerManager.setBass(preset.bassBoost)
        EqualizerManager.setVirtual(preset.virtualizer)
        setPreamp(preset.preampDb)
        setReverbPreset(RoomReverbPreset.entries.getOrElse(preset.reverbPreset) {
            RoomReverbPreset.OFF
        })
    }

    fun deleteCustomPreset(name: String) {
        customPresets.removeAll { it.name == name }
        persistCustomPresets()
    }

    private fun applyHardwareEffects() {
        val active = EqualizerManager.isEnabled && !isBypassedForCompare
        runCatching {
            loudnessEnhancer?.let { enhancer ->
                enhancer.setTargetGain(if (active) preampDb * 100 else 0)
                enhancer.enabled = active && preampDb > 0
            }
        }.onFailure { Log.w(TAG, "Unable to apply preamp: ${it.message}") }
        runCatching {
            presetReverb?.let { effect ->
                effect.preset = if (active) reverb.presetValue else PresetReverb.PRESET_NONE
                effect.enabled = active && reverb != RoomReverbPreset.OFF
            }
        }.onFailure { Log.w(TAG, "Unable to apply reverb: ${it.message}") }
    }

    private fun loadCustomPresets(preferences: SharedPreferences) {
        val raw = preferences.getString(KEY_CUSTOM_PRESETS, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val restored = buildList {
                for (index in 0 until array.length()) {
                    val json = array.optJSONObject(index) ?: continue
                    val bandsJson = json.optJSONArray("bands") ?: continue
                    val name = json.optString("name").trim()
                    if (name.isBlank()) continue
                    add(
                        CustomEqPreset(
                            name = name,
                            bandLevels = List(bandsJson.length()) { bandIndex ->
                                bandsJson.optInt(bandIndex, 0).coerceIn(-15, 15)
                            },
                            bassBoost = json.optInt("bass", 0).coerceIn(0, 1000),
                            virtualizer = json.optInt("virtual", 0).coerceIn(0, 1000),
                            preampDb = json.optInt("preamp", 0).coerceIn(0, 10),
                            reverbPreset = json.optInt("reverb", 0),
                        )
                    )
                }
            }
            customPresets.clear()
            customPresets.addAll(restored)
        }.onFailure { Log.w(TAG, "Unable to load custom presets: ${it.message}") }
    }

    private fun persistCustomPresets() {
        val preferences = prefs ?: return
        val array = JSONArray()
        customPresets.forEach { preset ->
            array.put(
                JSONObject()
                    .put("name", preset.name)
                    .put("bands", JSONArray(preset.bandLevels))
                    .put("bass", preset.bassBoost)
                    .put("virtual", preset.virtualizer)
                    .put("preamp", preset.preampDb)
                    .put("reverb", preset.reverbPreset)
            )
        }
        preferences.edit().putString(KEY_CUSTOM_PRESETS, array.toString()).apply()
    }

    fun releaseEffects() {
        if (isBypassedForCompare) setCompareBypass(false)
        runCatching { loudnessEnhancer?.release() }
            .onFailure { Log.w(TAG, "Unable to release preamp effect: ${it.message}") }
        runCatching { presetReverb?.release() }
            .onFailure { Log.w(TAG, "Unable to release reverb effect: ${it.message}") }
        loudnessEnhancer = null
        presetReverb = null
        attachedSessionId = 0
    }
}
