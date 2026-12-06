package com.liquid.player.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.liquid.player.playback.MicPa
import com.liquid.player.playback.SirenEngine
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private val PaGold = Color(0xFFFFC928)
private val PaPanel = Color(0xFF101116)
private val PaLine = Color(0xFF8C7028)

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

@Composable
private fun PaKey(text: String, selected: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp)
            .background(
                if (selected) Brush.verticalGradient(listOf(Color(0xFFFFE9A0), PaGold, Color(0xFFB98712)))
                else Brush.verticalGradient(listOf(Color(0xFF30323A), Color(0xFF17191F))),
                RoundedCornerShape(9.dp)
            )
            .then(Modifier.pressable(onClick))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) Color(0xFF17130A) else Color(0xFFE8E8EA),
            fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun PaDial(title: String, value: String, angle: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(82.dp).pressable(onClick), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val r = size.minDimension * .46f
                drawCircle(Color(0xFF090A0D), r, c)
                drawCircle(Color(0xFF4B4D54), r * .91f, c, style = Stroke(width = 2.dp.toPx()))
                repeat( fortyTicks ) { i ->
                    val a = Math.toRadians((i * 9.0) - 135.0)
                    val inner = r * if (i % 5 == 0) .76f else .83f
                    val outer = r * .94f
                    drawLine(Color(0xFF777982), Offset(c.x + kotlin.math.cos(a).toFloat() * inner, c.y + kotlin.math.sin(a).toFloat() * inner), Offset(c.x + kotlin.math.cos(a).toFloat() * outer, c.y + kotlin.math.sin(a).toFloat() * outer), strokeWidth = if (i % 5 == 0) 2.dp.toPx() else 1.dp.toPx())
                }
                drawCircle(Color(0xFF22242B), r * .73f, c)
                drawCircle(Color(0xFF08090C), r * .64f, c, style = Stroke(width = 2.dp.toPx()))
                val a = Math.toRadians((angle - 135f).toDouble())
                drawLine(Color(0xFFB8BAC1), c, Offset(c.x + kotlin.math.cos(a).toFloat() * r * .58f, c.y + kotlin.math.sin(a).toFloat() * r * .58f), strokeWidth = 5.dp.toPx())
                drawCircle(Color(0xFFFFE7A0), 3.dp.toPx(), Offset(c.x + kotlin.math.cos(a).toFloat() * r * .58f, c.y + kotlin.math.sin(a).toFloat() * r * .58f))
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(title, color = Color(0xFFD7BD72), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 10.sp)
    }
}

private const val fortyTicks = 40

@Composable
private fun PaHoldKey(text: String, modifier: Modifier = Modifier, onHold: () -> Unit, onRelease: () -> Unit) {
    Box(modifier.height(70.dp).background(Brush.verticalGradient(listOf(Color(0xFFFFFBEA), Color(0xFFD8D1B8))), RoundedCornerShape(12.dp))
        .pointerInput(Unit) { detectTapGestures(onPress = { onHold(); tryAwaitRelease(); onRelease() }) }, contentAlignment = Alignment.Center) {
        Text(text, color = Color(0xFF171717), fontSize = 19.sp, fontWeight = FontWeight.Black)
    }
}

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
    var videoPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var videoSample by remember { mutableIntStateOf(0) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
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
    fun stopVideoSample() {
        runCatching { videoPlayer?.stop() }
        runCatching { videoPlayer?.release() }
        videoPlayer = null
        videoSample = 0
    }
    fun selectMode(mode: SirenEngine.Mode?) {
        if (mode == null) {
            siren.stop()
            active = null
        } else {
            stopVideoSample()
            siren.volume = sirenVol
            siren.play(mode)
            active = mode
        }
    }
    fun playVideoSample(sample: Int, resource: Int) {
        stopVideoSample()
        selectMode(null)
        stopOwn()
        runCatching {
            val mp = MediaPlayer.create(ctx, resource)
            mp.setVolume(sirenVol, sirenVol)
            mp.setOnCompletionListener { stopVideoSample() }
            mp.start()
            videoPlayer = mp
            videoSample = sample
        }.onFailure {
            Toast.makeText(ctx, "Не удалось запустить сэмпл", Toast.LENGTH_SHORT).show()
        }
    }
    var hasMic by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }

    DisposableEffect(Unit) {
        onDispose {
            siren.stop()
            mic.stop()
            runCatching { ownPlayer?.release() }
            runCatching { videoPlayer?.release() }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF090A0D), Color(0xFF15161B), Color(0xFF08090B))))
            .statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 15.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("HAZARD 7007", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                Text("LIQUID PLAYER  •  CONTROL UNIT", color = PaGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.size(42.dp).pressable {
                siren.stop(); mic.stop(); stopOwn(); onClose()
            }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Закрыть", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(10.dp))

        Column(
            Modifier.fillMaxWidth().background(PaPanel, RoundedCornerShape(12.dp))
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("HAZARD 7007", color = PaGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(if (talking) "PA • МИКРОФОН АКТИВЕН" else if (active != null) "ВКЛЮЧЕНО • ${active!!.label.uppercase()}" else "ВЫКЛЮЧЕНО",
                        color = if (talking || active != null) Color(0xFF9BE36B) else Color(0xFF777982), fontSize = 10.sp)
                }
                Box(Modifier.size(30.dp).background(Color(0xFF252830), CircleShape).pressable { selectMode(null); stopOwn() },
                    contentAlignment = Alignment.Center) {
                    Text("⏻", color = PaGold, fontSize = 19.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().height(12.dp).background(Color(0xFF25282E), RoundedCornerShape(3.dp)).padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(24) { i ->
                    Box(Modifier.weight(1f).fillMaxHeight().background(
                        if (i < if (talking) 24 else if (active != null) 18 else 0)
                            if (i > 20) Color(0xFFFF4B43) else Color(0xFF8CCB45)
                        else Color(0xFF353941), RoundedCornerShape(1.dp)))
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().background(PaLine, RoundedCornerShape(10.dp)).padding(2.dp)
                .background(Color(0xFF24232A), RoundedCornerShape(8.dp)).padding(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    PaDial("OFF / VOL", "${(sirenVol * 100).toInt()}%", sirenVol * 270f, onClick = {
                        sirenVol = if (sirenVol >= .95f) .2f else (sirenVol + .2f).coerceAtMost(1f)
                        siren.volume = sirenVol
                    })
                    PaDial("MODE", active?.label?.uppercase() ?: "STANDBY", when(active) { SirenEngine.Mode.HILO -> 25f; SirenEngine.Mode.YELP -> 75f; SirenEngine.Mode.WAIL -> 125f; else -> 180f }, onClick = {
                        val modes = listOf(SirenEngine.Mode.HILO, SirenEngine.Mode.YELP, SirenEngine.Mode.WAIL, SirenEngine.Mode.PULSAR)
                        val next = (modes.indexOf(active).let { if (it < 0) 0 else (it + 1) % modes.size })
                        selectMode(modes[next])
                    })
                }
                Spacer(Modifier.height(7.dp))
                Text("PREMIER HAZARD   •   7007", color = Color(0xFFD7BD72), fontSize = 9.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            Text("РЕЖИМ РАБОТЫ", color = PaGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PaKey("HI-LO", active == SirenEngine.Mode.HILO, Modifier.weight(1f)) { selectMode(if (active == SirenEngine.Mode.HILO) null else SirenEngine.Mode.HILO) }
                PaKey("YELP", active == SirenEngine.Mode.YELP, Modifier.weight(1f)) { selectMode(if (active == SirenEngine.Mode.YELP) null else SirenEngine.Mode.YELP) }
                PaKey("WAIL", active == SirenEngine.Mode.WAIL, Modifier.weight(1f)) { selectMode(if (active == SirenEngine.Mode.WAIL) null else SirenEngine.Mode.WAIL) }
            }
            Spacer(Modifier.height(7.dp))
            PaKey("PULSAR", active == SirenEngine.Mode.PULSAR, Modifier.fillMaxWidth()) {
                selectMode(if (active == SirenEngine.Mode.PULSAR) null else SirenEngine.Mode.PULSAR)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PaHoldKey("MAN", Modifier.weight(1f), onHold = { selectMode(SirenEngine.Mode.WAIL) }, onRelease = { selectMode(null) })
                PaHoldKey("HORN", Modifier.weight(1f), onHold = { selectMode(SirenEngine.Mode.HORN) }, onRelease = { selectMode(null) })
            }
            Spacer(Modifier.height(8.dp))
            PaKey("■   СТОП ВСЁ", false, Modifier.fillMaxWidth()) { selectMode(null); stopOwn(); stopVideoSample(); mic.stop(); talking = false }
            Spacer(Modifier.height(8.dp))
            Text("ГРОМКОСТЬ СИГНАЛА  ${(sirenVol * 100).toInt()}%", color = Color(0xFFB8BAC1), fontSize = 10.sp)
            Slider(value = sirenVol, onValueChange = { sirenVol = it; siren.volume = it },
                valueRange = 0.05f..1f, colors = SliderDefaults.colors(thumbColor = PaGold, activeTrackColor = PaGold,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)))
        }

        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().background(PaPanel, RoundedCornerShape(12.dp)).padding(10.dp)) {
            Text("ГОЛОС / PTT", color = PaGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("Нажми и удерживай, чтобы говорить через динамик", color = Color(0xFF9A9CA4), fontSize = 10.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaKey("К ОБЫЧНОМУ", false, Modifier.weight(1f)) { selectMode(null) }
                PaKey("ВНИМАНИЕ!", false, Modifier.weight(1f)) { selectMode(SirenEngine.Mode.YELP) }
            }
            Spacer(Modifier.height(10.dp))
            val talkScale by animateFloatAsState(if (talking) 1.08f else 1f, spring(0.5f, 220f), label = "ptt")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(92.dp).graphicsLayer { scaleX = talkScale; scaleY = talkScale }
                    .background(if (talking) Brush.verticalGradient(listOf(Color(0xFFE45A5A), Color(0xFF8F1F1F))) else Brush.verticalGradient(listOf(Color(0xFFFFE7A0), PaGold, Color(0xFFB98712))), CircleShape)
                    .pointerInput(hasMic) {
                        detectTapGestures(onPress = {
                            if (!hasMic) launcher.launch(Manifest.permission.RECORD_AUDIO)
                            else {
                                selectMode(null)
                                mic.gain = micGain
                                talking = true
                                mic.start()
                                tryAwaitRelease()
                                mic.stop()
                                talking = false
                            }
                        })
                    }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Mic, "PTT", tint = if (talking) Color.White else Color(0xFF211A08), modifier = Modifier.size(38.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("УСИЛЕНИЕ ГОЛОСА  ${String.format(Locale.US, "%.1f", micGain)}×", color = Color(0xFFB8BAC1), fontSize = 10.sp)
            Slider(value = micGain, onValueChange = { micGain = it; mic.gain = it }, valueRange = 1f..4f,
                colors = SliderDefaults.colors(thumbColor = PaGold, activeTrackColor = PaGold, inactiveTrackColor = Color.White.copy(alpha = 0.18f)))
            Text("РЕВЕРБЕРАЦИЯ  ${(rvMix * 100).toInt()}%", color = Color(0xFFB8BAC1), fontSize = 10.sp)
            Slider(value = rvMix, onValueChange = { rvMix = it; mic.reverbMix = it }, valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = PaGold, activeTrackColor = PaGold, inactiveTrackColor = Color.White.copy(alpha = 0.18f)))
            Text("РАЗМЕР ПОМЕЩЕНИЯ  ${(rvSize * 100).toInt()}%", color = Color(0xFFB8BAC1), fontSize = 10.sp)
            Slider(value = rvSize, onValueChange = { rvSize = it; mic.reverbSize = it }, valueRange = 0f..1f,
                colors = SliderDefaults.colors(thumbColor = PaGold, activeTrackColor = PaGold, inactiveTrackColor = Color.White.copy(alpha = 0.18f)))
        }

        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().background(PaPanel, RoundedCornerShape(12.dp)).padding(10.dp)) {
            Text("СЭМПЛЫ ИЗ ТВОЕГО ВИДЕО", color = PaGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("Три фрагмента исходной записи — можно прослушать отдельно", color = Color(0xFF9A9CA4), fontSize = 10.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                PaKey(if (videoSample == 1) "STOP 1" else "CLIP 1", videoSample == 1, Modifier.weight(1f)) {
                    if (videoSample == 1) stopVideoSample() else playVideoSample(1, com.liquid.player.R.raw.video_sample_1)
                }
                PaKey(if (videoSample == 2) "STOP 2" else "CLIP 2", videoSample == 2, Modifier.weight(1f)) {
                    if (videoSample == 2) stopVideoSample() else playVideoSample(2, com.liquid.player.R.raw.video_sample_2)
                }
                PaKey(if (videoSample == 3) "STOP 3" else "CLIP 3", videoSample == 3, Modifier.weight(1f)) {
                    if (videoSample == 3) stopVideoSample() else playVideoSample(3, com.liquid.player.R.raw.video_sample_3)
                }
            }
            Spacer(Modifier.height(5.dp))
            Text("Фрагменты не размечены как заводские режимы HAZARD 7007.", color = Color(0xFF777982), fontSize = 9.sp)
        }

        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().background(PaPanel, RoundedCornerShape(12.dp)).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("МОИ ЗВУКИ", color = PaGold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Box(Modifier.size(36.dp).pressable { pick.launch(arrayOf("audio/*")) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, "Добавить звук", tint = PaGold)
                }
            }
            Text("Добавь собственные аудиофайлы", color = Color(0xFF9A9CA4), fontSize = 10.sp)
            own.forEach { snd ->
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth().background(Color(0xFF20232A), RoundedCornerShape(8.dp)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(snd.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                    PaKey(if (ownActive == snd.uri) "СТОП" else "PLAY") { 
                        if (ownActive == snd.uri) stopOwn() else {
                            selectMode(null); stopOwn()
                            try {
                                val mp = MediaPlayer()
                                mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                                mp.setDataSource(ctx, snd.uri)
                                mp.setVolume(sirenVol, sirenVol)
                                mp.setOnCompletionListener { stopOwn() }
                                mp.prepare(); mp.start()
                                ownPlayer = mp; ownActive = snd.uri
                            } catch (_: Throwable) { Toast.makeText(ctx, "Не удалось открыть файл", Toast.LENGTH_SHORT).show() }
                        }
                    }
                }
            }
            if (own.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Пока нет добавленных звуков", color = Color(0xFF777982), fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Только для игр и развлечений. Не используй на дорогах и не имитируй сигналы экстренных служб.",
            color = Color(0xFF777982), fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Text(
            "MADE BY ASIMAN (@SPARXIE1K)",
            color = PaGold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.4.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(20.dp))
    }
}
