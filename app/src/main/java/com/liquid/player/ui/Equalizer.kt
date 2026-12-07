package com.liquid.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquid.player.playback.AudioFx
import java.util.Locale
import kotlin.math.roundToInt

private val BandColor = Color(0xFF7FD6FF)
private val BassColor = Color(0xFFFF8A4D)

private fun freqLabel(hz: Int): String =
    if (hz >= 1000) String.format(Locale.US, "%.1fk", hz / 1000f).replace(".0k", "k") else "$hz"

@Composable
fun EqualizerSheet(onClose: () -> Unit) {
    val fx = AudioFx
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xF5101016), Color(0xFA08080C))))
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Звук",
                style = TitleStyle.copy(fontSize = 44.sp),
                modifier = Modifier.weight(1f).appear(0),
            )
            Box(Modifier.size(48.dp).pressable(onClose), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Закрыть", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(Modifier.appear(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Chip(if (fx.enabled) "Включён" else "Выключен", fx.enabled, BandColor) { fx.updateEnabled(!fx.enabled) }
            Chip("Сбросить всё", false, BandColor) { fx.reset() }
        }

        Spacer(Modifier.height(18.dp))
        Text("Пресеты", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).appear(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            fx.presets.forEach { p ->
                Chip(p.name, fx.preset == p.name, BassColor) { fx.applyPreset(p) }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Эквалайзер", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(10.dp))
        if (!fx.available || fx.bands.isEmpty()) {
            Text(
                "Системный эквалайзер недоступен на этом устройстве. Бас и громкость ниже могут работать.",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 14.sp,
            )
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .glass(RoundedCornerShape(32.dp), base = Color(0x33000000))
                    .padding(vertical = 18.dp, horizontal = 6.dp)
                    .appear(3),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                fx.bands.forEachIndexed { i, level ->
                    BandSlider(
                        label = freqLabel(fx.freqs.getOrElse(i) { 0 }),
                        level = level,
                        min = fx.minLevel,
                        max = fx.maxLevel,
                        color = if ((fx.freqs.getOrElse(i) { 9999 }) <= 250) BassColor else BandColor,
                    ) { fx.setBand(i, it) }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        FxSlider(
            "СУПЕР-БАС",
            "DSP-усиление до +64 дБ с гармониками и мягким лимитером. Это цифровой запас обработки, а не гарантированная громкость.",
            fx.superBass,
            BassColor,
            label = { "+${(it / 1000f * 64f).toInt()} дБ" },
        ) { fx.updateSuperBass(it) }
        Spacer(Modifier.height(14.dp))
        FxSlider(
            "Частота баса",
            "Ниже — глубже и «гуще», выше — плотнее и ближе",
            (fx.bassFreq - 50) * 10,
            BassColor,
            label = { "${50 + it / 10} Гц" },
        ) { fx.updateBassFreq(50 + it / 10) }
        Spacer(Modifier.height(14.dp))
        FxSlider("Бас (системный)", "Штатное усиление низких частот Android", fx.bass, BassColor) { fx.updateBass(it) }
        Spacer(Modifier.height(14.dp))
        FxSlider("Объём 3D", "Шире сцена, особенно в наушниках", fx.virtualizer, BandColor) { fx.updateVirtualizer(it) }
        Spacer(Modifier.height(14.dp))
        FxSlider("Громкость+", "Дополнительное усиление. Если хрипит — убавь", fx.loudness, BassColor) { fx.updateLoudness(it) }

        Spacer(Modifier.height(26.dp))
        Text("Реверберация", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            fx.reverbPresets.forEach { t ->
                Chip(t.first, fx.reverbSize == t.second && fx.reverbAmount == t.third, BandColor) { fx.applyReverbPreset(t) }
            }
        }
        Spacer(Modifier.height(14.dp))
        FxSlider("Количество эха", "Сколько реверберации добавить", fx.reverbAmount, BandColor) { fx.updateReverbAmount(it) }
        Spacer(Modifier.height(14.dp))
        FxSlider("Размер помещения", "Длина «хвоста» эха", fx.reverbSize, BandColor) { fx.updateReverbSize(it) }

        Spacer(Modifier.height(26.dp))
        Text("Мои звуки", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(4.dp))
        Text(
            "Сохрани текущие настройки (эквалайзер, бас, реверб) и включай одним нажатием. Удерживай, чтобы удалить.",
            color = Color.White.copy(alpha = 0.5f),
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Chip("+ Сохранить текущий", false, BassColor) { fx.saveUserPreset() }
            fx.userPresets.toList().forEach { u ->
                Box(
                    Modifier
                        .glass(
                            RoundedCornerShape(50),
                            tint = if (fx.preset == u.name) BassColor else Color.White,
                            strength = if (fx.preset == u.name) 1.8f else 0.8f,
                            base = Color(0x33000000),
                        )
                        .pointerInput(u) {
                            detectTapGestures(onTap = { fx.applyUserPreset(u) }, onLongPress = { fx.deleteUserPreset(u) })
                        }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(u.name, color = Color.White, fontSize = 15.sp) }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "Режим +64 дБ — экстремальная цифровая настройка: лимитер уменьшает клиппинг, но не защищает гарантированно динамики и слух. " +
                "Начинай с малого уровня; наушники и динамики могут перегреваться или искажать звук. Часть телефонов ограничивает эффекты.",
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun FxSlider(
    title: String,
    subtitle: String,
    value: Int,
    color: Color,
    label: (Int) -> String = { "${it / 10}%" },
    onChange: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            }
            Text(label(value), color = color, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..1000f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = color,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
    }
}

@Composable
private fun BandSlider(label: String, level: Int, min: Int, max: Int, color: Color, onChange: (Int) -> Unit) {
    var hPx by remember { mutableFloatStateOf(1f) }
    fun levelFor(y: Float): Int {
        val f = 1f - (y / hPx).coerceIn(0f, 1f)
        return (min + f * (max - min)).roundToInt()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            String.format(Locale.US, "%+.1f", level / 100f),
            color = Color.White,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(44.dp),
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .width(42.dp)
                .height(210.dp)
                .onSizeChanged { hPx = it.height.toFloat().coerceAtLeast(1f) }
                .glass(RoundedCornerShape(21.dp), base = Color(0x33000000))
                .pointerInput(min, max) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        onChange(levelFor(change.position.y))
                    }
                }
                .pointerInput(min, max) {
                    detectTapGestures { off -> onChange(levelFor(off.y)) }
                }
                .drawBehind {
                    val range = (max - min).toFloat().coerceAtLeast(1f)
                    val zeroY = size.height * (max / range)
                    val levelY = size.height * ((max - level) / range)
                    val top = minOf(zeroY, levelY)
                    val bottom = maxOf(zeroY, levelY)
                    drawRoundRect(
                        color.copy(alpha = 0.75f),
                        topLeft = Offset(size.width * 0.3f, top),
                        size = Size(size.width * 0.4f, (bottom - top).coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(size.width * 0.2f),
                    )
                    drawLine(
                        Color.White.copy(alpha = 0.3f),
                        Offset(size.width * 0.12f, zeroY),
                        Offset(size.width * 0.88f, zeroY),
                        strokeWidth = 2f,
                    )
                    drawCircle(Color.White, radius = size.width * 0.3f, center = Offset(size.width / 2f, levelY))
                },
        )
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
    }
}
