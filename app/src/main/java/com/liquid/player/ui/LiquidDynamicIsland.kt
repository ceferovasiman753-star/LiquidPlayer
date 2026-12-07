package com.liquid.player.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liquid.player.PlayerViewModel
import com.liquid.player.UiState

/** In-app iPhone-inspired live activity. Android lock-screen controls remain provided by MediaSession. */
@Composable
fun LiquidDynamicIsland(
    state: UiState,
    vm: PlayerViewModel,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.current ?: return
    var expanded by remember { mutableStateOf(false) }
    val pulse = rememberInfiniteTransition(label = "island-pulse")
    val glow by pulse.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "island-glow",
    )

    Row(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 5.dp)
            .width(if (expanded) 310.dp else 190.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xF51C2029), Color(0xE90A0B10), track.accent.copy(alpha = 0.30f + glow * 0.12f))
                )
            )
            .glass(RoundedCornerShape(32.dp), tint = track.accent, strength = 1.55f, base = Color(0xE80A0B10), rainbowEdge = true)
            .animateContentSize(tween(420, easing = FastOutSlowInEasing))
            .pressable { if (expanded) onOpenPlayer() else expanded = true }
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            Modifier.size(9.dp).clip(CircleShape).background(if (state.isPlaying) track.accent else Color.White.copy(alpha = 0.45f))
        )
        if (!expanded) {
            Text(
                track.title,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(4) { i ->
                    val h = if (state.isPlaying) (5 + ((i * 3 + glow * 10).toInt() % 10)).dp else 4.dp
                    Box(Modifier.width(2.dp).height(h).clip(CircleShape).background(track.accent))
                }
            }
        } else {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(track.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = Color.White.copy(alpha = 0.58f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(30.dp).pressable { vm.togglePlay() }, contentAlignment = Alignment.Center) {
                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Воспроизведение", tint = Color.White, modifier = Modifier.size(21.dp))
            }
            Box(Modifier.size(30.dp).pressable { vm.next() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SkipNext, "Следующий трек", tint = Color.White, modifier = Modifier.size(21.dp))
            }
        }
    }
}
