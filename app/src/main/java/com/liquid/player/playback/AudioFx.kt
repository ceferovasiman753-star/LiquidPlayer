package com.liquid.player.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.EnvironmentalReverb
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AuxEffectInfo
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONArray
import org.json.JSONObject

class FxPreset(
    val name: String,
    /** Gain curve by frequency in Hz: -1..1 of the band range. */
    val curve: (Int) -> Float,
    val bass: Int,
    val virtualizer: Int,
    val loudness: Int,
    val superBass: Int = 0,
)

/**
 * System audio effects (equalizer, bass boost, 3D virtualizer, loudness) attached to the
 * player's audio session. Lives for the whole process so settings survive the UI.
 */
class UserPreset(
    val name: String,
    val bands: List<Int>,
    val bass: Int,
    val virt: Int,
    val loud: Int,
    val rSize: Int,
    val rAmt: Int,
    val sBass: Int = 0,
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object AudioFx {
    /** Own DSP bass amplifier (inserted into the ExoPlayer audio sink). */
    val bassDsp = BassProcessor()

    /** Super bass 0..1000 (up to +64 dB DSP gain + harmonics; soft-limited) and its centre frequency in Hz. */
    var superBass by mutableIntStateOf(0)
        private set
    var bassFreq by mutableIntStateOf(90)
        private set

    private var rev: EnvironmentalReverb? = null
    private var player: ExoPlayer? = null

    /** Reverb: room size 0..1000, wet amount 0..1000. */
    var reverbSize by mutableIntStateOf(500)
        private set
    var reverbAmount by mutableIntStateOf(0)
        private set
    val reverbPresets: List<Triple<String, Int, Int>> = listOf(
        Triple("Выкл", 500, 0),
        Triple("Комната", 150, 250),
        Triple("Зал", 450, 400),
        Triple("Собор", 900, 550),
        Triple("Пластина", 300, 450),
    )
    val userPresets = mutableStateListOf<UserPreset>()

    private var eq: Equalizer? = null
    private var bb: BassBoost? = null
    private var vz: Virtualizer? = null
    private var le: LoudnessEnhancer? = null
    private var prefs: SharedPreferences? = null
    private var session = 0

    var enabled by mutableStateOf(true)
        private set
    var available by mutableStateOf(false)
        private set
    var minLevel by mutableIntStateOf(-1500)
        private set
    var maxLevel by mutableIntStateOf(1500)
        private set
    var freqs by mutableStateOf<List<Int>>(emptyList())
        private set
    val bands = mutableStateListOf<Int>()

    /** 0..1000 */
    var bass by mutableIntStateOf(0)
        private set
    var virtualizer by mutableIntStateOf(0)
        private set
    /** 0..1000 (millibels of extra gain) */
    var loudness by mutableIntStateOf(0)
        private set
    var preset by mutableStateOf("")
        private set

    val presets: List<FxPreset> = listOf(
        FxPreset("Плоский", { 0f }, 0, 0, 0),
        FxPreset("Бас+", { f -> if (f <= 120) 0.6f else if (f <= 500) 0.3f else 0f }, 500, 0, 0, 350),
        FxPreset(
            "Бас МАКС",
            { f -> if (f <= 120) 1f else if (f <= 500) 0.5f else if (f <= 3000) 0f else 0.1f },
            1000, 0, 500, 1000,
        ),
        FxPreset(
            "Для машины",
            { f -> if (f <= 120) 0.7f else if (f <= 500) 0.25f else if (f <= 3000) -0.1f else 0.45f },
            700, 300, 300, 700,
        ),
        FxPreset(
            "Вокал",
            { f -> if (f <= 120) -0.3f else if (f <= 500) 0f else if (f <= 3000) 0.5f else if (f <= 8000) 0.3f else 0f },
            0, 0, 0,
        ),
        FxPreset("Чёткие верха", { f -> if (f <= 200) -0.2f else if (f <= 3000) 0f else 0.7f }, 0, 0, 0),
        FxPreset("Subwoofer", { f -> if (f <= 100) 0.95f else if (f <= 350) 0.35f else 0f }, 850, 0, 180, 900),
        FxPreset("Club", { f -> if (f <= 120) 0.75f else if (f <= 500) 0.25f else if (f >= 7000) 0.45f else 0.05f }, 650, 250, 180, 650),
        FxPreset("Hip-hop", { f -> if (f <= 100) 0.9f else if (f <= 500) 0.25f else if (f >= 6000) 0.25f else 0f }, 700, 0, 120, 780),
        FxPreset("Rock", { f -> if (f <= 100) 0.3f else if (f in 800..5000) 0.45f else if (f >= 7000) 0.3f else 0f }, 300, 120, 80, 250),
    )

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("liquid_fx", Context.MODE_PRIVATE)
        prefs = p
        enabled = p.getBoolean("enabled", true)
        bass = p.getInt("bass", 0)
        virtualizer = p.getInt("virt", 0)
        loudness = p.getInt("loud", 0)
        preset = p.getString("preset", "").orEmpty()
        superBass = p.getInt("sbass", 0)
        bassFreq = p.getInt("bfreq", 90)
        reverbSize = p.getInt("rsize", 500)
        reverbAmount = p.getInt("ramt", 0)
        runCatching {
            val arr = JSONArray(p.getString("user_presets", "[]"))
            userPresets.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val b = o.getJSONArray("bands")
                userPresets.add(
                    UserPreset(
                        o.getString("name"),
                        (0 until b.length()).map { b.getInt(it) },
                        o.optInt("bass"), o.optInt("virt"), o.optInt("loud"),
                        o.optInt("rSize", 500), o.optInt("rAmt", 0), o.optInt("sBass", 0),
                    )
                )
            }
        }
    }

    /** Call once with the shared player so the reverb can be wired as an auxiliary effect. */
    fun bindPlayer(p: ExoPlayer) {
        player = p
        applyReverb()
    }

    private fun applyReverb() {
        val p = player ?: return
        try {
            if (!enabled || reverbAmount <= 0) {
                p.clearAuxEffectInfo()
                rev?.setEnabled(false)
                return
            }
            if (rev == null) rev = EnvironmentalReverb(0, 0)
            val r = rev ?: return
            r.setDecayTime((300 + reverbSize * 4.7f).toInt())
            r.setDecayHFRatio(700)
            r.setRoomLevel(0)
            r.setRoomHFLevel(0)
            r.setReflectionsLevel(-1000)
            r.setReverbLevel(-200)
            r.setDiffusion(1000)
            r.setDensity(1000)
            r.setEnabled(true)
            p.setAuxEffectInfo(AuxEffectInfo(r.id, (reverbAmount / 1000f * 0.9f).coerceIn(0f, 1f)))
        } catch (_: Throwable) {
        }
    }

    fun updateReverbSize(v: Int) {
        reverbSize = v.coerceIn(0, 1000)
        applyAll()
    }

    fun updateReverbAmount(v: Int) {
        reverbAmount = v.coerceIn(0, 1000)
        applyAll()
    }

    fun applyReverbPreset(t: Triple<String, Int, Int>) {
        reverbSize = t.second
        reverbAmount = t.third
        applyAll()
    }

    fun saveUserPreset() {
        val name = "Мой звук ${userPresets.size + 1}"
        userPresets.add(
            UserPreset(name, bands.toList(), bass, virtualizer, loudness, reverbSize, reverbAmount, superBass)
        )
        preset = name
        save()
    }

    fun applyUserPreset(u: UserPreset) {
        for (i in bands.indices) bands[i] = (u.bands.getOrNull(i) ?: 0).coerceIn(minLevel, maxLevel)
        bass = u.bass
        virtualizer = u.virt
        loudness = u.loud
        reverbSize = u.rSize
        reverbAmount = u.rAmt
        superBass = u.sBass
        preset = u.name
        applyAll()
    }

    fun deleteUserPreset(u: UserPreset) {
        userPresets.remove(u)
        save()
    }

    @Synchronized
    fun attach(sessionId: Int) {
        if (sessionId == 0) return
        session = sessionId
        release()
        eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
        bb = runCatching { BassBoost(0, sessionId) }.getOrNull()
        vz = runCatching { Virtualizer(0, sessionId) }.getOrNull()
        le = runCatching { LoudnessEnhancer(sessionId) }.getOrNull()

        val e = eq
        if (e != null) {
            val n = e.numberOfBands.toInt()
            val range = e.bandLevelRange
            minLevel = range[0].toInt()
            maxLevel = range[1].toInt()
            freqs = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }
            val saved = prefs?.getString("bands", "").orEmpty()
                .split(",").mapNotNull { it.toIntOrNull() }
            bands.clear()
            for (i in 0 until n) bands.add((saved.getOrNull(i) ?: 0).coerceIn(minLevel, maxLevel))
        }
        available = e != null
        applyAll()
    }

    private fun release() {
        runCatching { eq?.release() }
        runCatching { bb?.release() }
        runCatching { vz?.release() }
        runCatching { le?.release() }
        eq = null
        bb = null
        vz = null
        le = null
    }

    private fun applyAll() {
        eq?.let { e ->
            runCatching {
                bands.forEachIndexed { i, l -> e.setBandLevel(i.toShort(), l.toShort()) }
                e.setEnabled(enabled)
            }
        }
        bb?.let { b ->
            runCatching {
                if (b.strengthSupported) b.setStrength(bass.toShort())
                b.setEnabled(enabled && bass > 0)
            }
        }
        vz?.let { v ->
            runCatching {
                if (v.strengthSupported) v.setStrength(virtualizer.toShort())
                v.setEnabled(enabled && virtualizer > 0)
            }
        }
        le?.let { l ->
            runCatching {
                l.setTargetGain(loudness)
                l.setEnabled(enabled && loudness > 0)
            }
        }
        applyReverb()
        bassDsp.boostDb = superBass / 1000f * 64f
        bassDsp.harmMix = superBass / 1000f * 0.5f
        bassDsp.freq = bassFreq.toFloat()
        bassDsp.active = enabled && superBass > 0
        save()
    }

    private fun presetsJson(): String {
        val arr = JSONArray()
        userPresets.forEach { u ->
            arr.put(
                JSONObject()
                    .put("name", u.name)
                    .put("bands", JSONArray(u.bands))
                    .put("bass", u.bass).put("virt", u.virt).put("loud", u.loud)
                    .put("rSize", u.rSize).put("rAmt", u.rAmt).put("sBass", u.sBass)
            )
        }
        return arr.toString()
    }

    private fun save() {
        prefs?.edit()
            ?.putBoolean("enabled", enabled)
            ?.putInt("bass", bass)
            ?.putInt("virt", virtualizer)
            ?.putInt("loud", loudness)
            ?.putString("preset", preset)
            ?.putString("bands", bands.joinToString(","))
            ?.putInt("sbass", superBass)
            ?.putInt("bfreq", bassFreq)
            ?.putInt("rsize", reverbSize)
            ?.putInt("ramt", reverbAmount)
            ?.putString("user_presets", presetsJson())
            ?.apply()
    }

    fun updateEnabled(on: Boolean) {
        enabled = on
        applyAll()
    }

    fun setBand(i: Int, level: Int) {
        if (i !in bands.indices) return
        bands[i] = level.coerceIn(minLevel, maxLevel)
        preset = ""
        applyAll()
    }

    fun updateSuperBass(v: Int) {
        superBass = v.coerceIn(0, 1000)
        preset = ""
        applyAll()
    }

    fun updateBassFreq(hz: Int) {
        bassFreq = hz.coerceIn(50, 150)
        preset = ""
        applyAll()
    }

    fun updateBass(v: Int) {
        bass = v.coerceIn(0, 1000)
        preset = ""
        applyAll()
    }

    fun updateVirtualizer(v: Int) {
        virtualizer = v.coerceIn(0, 1000)
        preset = ""
        applyAll()
    }

    fun updateLoudness(v: Int) {
        loudness = v.coerceIn(0, 1000)
        preset = ""
        applyAll()
    }

    fun applyPreset(p: FxPreset) {
        for (i in bands.indices) {
            val f = p.curve(freqs.getOrElse(i) { 1000 })
            bands[i] = (if (f >= 0f) f * maxLevel else f * -minLevel).toInt().coerceIn(minLevel, maxLevel)
        }
        bass = p.bass
        virtualizer = p.virtualizer
        loudness = p.loudness
        superBass = p.superBass
        preset = p.name
        applyAll()
    }

    /** Everything back to neutral. */
    fun reset() {
        for (i in bands.indices) bands[i] = 0
        bass = 0
        virtualizer = 0
        loudness = 0
        reverbSize = 500
        reverbAmount = 0
        superBass = 0
        bassFreq = 90
        preset = "Плоский"
        enabled = true
        applyAll()
    }
}
