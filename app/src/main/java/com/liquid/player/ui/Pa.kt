package com.liquid.player.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.liquid.player.playback.MicPa
import com.liquid.player.playback.SirenEngine
import java.util.Locale

private val PaColor = Color(0xFF6FA8FF)

private class OwnSound(val uri: Uri, val name: String)

private fun loadOwn(ctx: Context): List<OwnSound> = runCatching {
    val arr = JSONArray(ctx.getSharedPreferences("liquid_pa", Context.MODE_PRIVATE).getString("own", "[]"))
    (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        OwnSound(Uri.parse(o.getString("uri")), o.getString("name"))
    }
}.getOrDefault(emptyList())

private fun saveOwn(ctx: Context, list: List<OwnSound>) {
    val arr = JSONArray()
    list.forEach { arr.put(JSONObject().put("uri", it.uri.toString()).put("name", it.name)) }
    ctx.getSharedPreferences("liquid_pa", Context.MODE_PRIVATE).edit().putString("own", arr.toString()).apply()
}

private fun displayName(ctx: Context, uri: Uri): String {
    var name = "Мой звук"
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) name = c.getString(0).orEmpty().substringBeforeLast('.').ifBlank { name }
        }
    }
    return name.take(30)
}

/** "СГУ" for games / shows: synthesised alert tones + microphone megaphone. */
@Composable
fun PaSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val siren = remember { SirenEngine() }
    val mic = remember { MicPa() }
    var active by remember { mutableStateOf<SirenEngine.Mode?>(null) }
    var talking by remember { mutableStateOf(false) }
    var sirenVol by remember { mutableFloatStateOf(0.8f) }
    var micGain by remember { mutableFloatStateOf(2f) }
    var rvMix by remember { mutableFloatStateOf(0f) }
    var rvSize by remember { mutableFloatStateOf(0.5f) }
    val own = remember { mutableStateListOf<OwnSound>().also { it.addAll(loadOwn(ctx)) } }
    var ownActive by remember { mutableStateOf<Uri?>(null) }
    var ownPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            own.add(OwnSound(uri, displayName(ctx, uri)))
            saveOwn(ctx, own)
        }
    }
    fun stopOwn() {
        runCatching { ownPlayer?.stop() }
        runCatching { ownPlayer?.release() }
        ownPlayer = null
        ownActive = null
    }
    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }

    DisposableEffect(Unit) {
        onDispose {
            siren.stop()
            mic.stop()
            runCatching { ownPlayer?.release() }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xF5101018), Color(0xFA07070B))))
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("СГУ", style = TitleStyle.copy(fontSize = 44.sp), modifier = Modifier.weight(1f).appear(0))
            Box(
                Modifier.size(48.dp).pressable {
                    siren.stop()
                    mic.stop()
                    stopOwn()
                    onClose()
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.KeyboardArrowDown, "Закрыть", tint = Color.White, modifier = Modifier.size(32.dp)) }
        }
        Text(
            "Игрушка для игр и шоу. Не используй на дорогах и не изображай службы — звук может ввести людей в заблуждение.",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp,
        )

        Spacer(Modifier.height(22.dp))
        Text("Сигналы", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(12.dp))
        val modes = SirenEngine.Mode.values().toList()
        modes.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { m ->
                    val on = active == m
                    val glow by animateFloatAsState(if (on) 1f else 0f, spring(0.7f, 120f), label = "glow")
                    Box(
                        Modifier
                            .weight(1f)
                            .height(86.dp)
                            .pressable {
                                if (active == m) {
                                    siren.stop()
                                    active = null
                                } else {
                                    siren.volume = sirenVol
                                    siren.play(m)
                                    active = m
                                }
                            }
                            .glass(
                                RoundedCornerShape(28.dp),
                                tint = if (on) PaColor else Color.White,
                                strength = 0.8f + glow * 1.4f,
                                base = Color(0x33000000),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            m.label,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Light,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("Мои звуки", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(4.dp))
        Text(
            "Добавь свой аудиофайл. Нажми — играет, ещё раз — стоп. Удерживай, чтобы удалить.",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        own.toList().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { snd ->
                    val on = ownActive == snd.uri
                    Box(
                        Modifier
                            .weight(1f)
                            .height(72.dp)
                            .glass(
                                RoundedCornerShape(26.dp),
                                tint = if (on) PaColor else Color.White,
                                strength = if (on) 2f else 0.9f,
                                base = Color(0x33000000),
                            )
                            .pointerInput(snd) {
                                detectTapGestures(
                                    onTap = {
                                        if (ownActive == snd.uri) {
                                            stopOwn()
                                        } else {
                                            siren.stop()
                                            active = null
                                            stopOwn()
                                            try {
                                                val mp = MediaPlayer()
                                                mp.setAudioAttributes(
                                                    AudioAttributes.Builder()
                                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                                        .build()
                                                )
                                                mp.setDataSource(ctx, snd.uri)
                                                mp.setVolume(sirenVol, sirenVol)
                                                mp.setOnCompletionListener { stopOwn() }
                                                mp.prepare()
                                                mp.start()
                                                ownPlayer = mp
                                                ownActive = snd.uri
                                            } catch (_: Throwable) {
                                                Toast.makeText(ctx, "Не удалось открыть файл", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onLongPress = {
                                        if (ownActive == snd.uri) stopOwn()
                                        own.remove(snd)
                                        saveOwn(ctx, own)
                                    },
                                )
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            snd.name,
                            color = Color.White,
                            fontSize = 15.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
        GlassButton("Добавить свой звук", Icons.Rounded.Add, { pick.launch(arrayOf("audio/*")) }, tint = PaColor)
        Spacer(Modifier.height(22.dp))

        Text("Громкость сигнала", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
        Slider(
            value = sirenVol,
            onValueChange = {
                sirenVol = it
                siren.volume = it
            },
            valueRange = 0.05f..1f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = PaColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )

        Spacer(Modifier.height(24.dp))
        Text("Микрофон", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(4.dp))
        Text(
            if (hasMic) "Зажми кнопку и говори — голос пойдёт через динамик. Если свистит, убавь усиление и отодвинь телефон."
            else "Нужен доступ к микрофону — нажми на кнопку, чтобы разрешить.",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(16.dp))
        val talkScale by animateFloatAsState(if (talking) 1.12f else 1f, spring(0.5f, 220f), label = "talk")
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(128.dp)
                    .graphicsLayer {
                        scaleX = talkScale
                        scaleY = talkScale
                    }
                    .glass(
                        CircleShape,
                        tint = if (talking) Color(0xFFFF6B6B) else PaColor,
                        strength = if (talking) 2.2f else 1.3f,
                        base = Color(0x33000000),
                        rainbowEdge = talking,
                    )
                    .pointerInput(hasMic) {
                        detectTapGestures(
                            onPress = {
                                if (!hasMic) {
                                    launcher.launch(Manifest.permission.RECORD_AUDIO)
                                } else {
                                    mic.gain = micGain
                                    talking = true
                                    mic.start()
                                    tryAwaitRelease()
                                    mic.stop()
                                    talking = false
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Mic, "Говорить", tint = Color.White, modifier = Modifier.size(54.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Усиление голоса: " + String.format(Locale.US, "%.1f×", micGain),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 14.sp,
            textAlign = TextAlign.Start,
        )
        Slider(
            value = micGain,
            onValueChange = {
                micGain = it
                mic.gain = it
            },
            valueRange = 1f..4f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = PaColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
        Text("Реверберация голоса: " + (rvMix * 100).toInt() + "%", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
        Slider(
            value = rvMix,
            onValueChange = {
                rvMix = it
                mic.reverbMix = it
            },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = PaColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
        Text("Размер помещения: " + (rvSize * 100).toInt() + "%", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
        Slider(
            value = rvSize,
            onValueChange = {
                rvSize = it
                mic.reverbSize = it
            },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = PaColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
        Spacer(Modifier.height(18.dp))
        GlassButton("Сбросить настройки", Icons.Rounded.Refresh, {
            sirenVol = 0.8f
            siren.volume = 0.8f
            micGain = 2f
            mic.gain = 2f
            rvMix = 0f
            mic.reverbMix = 0f
            rvSize = 0.5f
            mic.reverbSize = 0.5f
        })
        Spacer(Modifier.height(30.dp))
    }
}
