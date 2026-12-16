package com.dynamicframe.presentation.slideshow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dynamicframe.domain.model.NightSchedule
import java.util.Locale

private val NightClockColor = Color(0xFFE8B86A)
private val NightTextColor = Color(0xFFCFC6B4)

/**
 * Capa del modo noche: oscurece todo el marco y muestra un reloj cálido que
 * cambia de sitio cada minuto (anti burn-in). No captura toques ni foco: los
 * controles siguen respondiendo y, al mostrarse, la capa se oculta.
 */
@Composable
fun NightModeOverlay(
    visible: Boolean,
    dimLevel: Float,
    minuteOfDay: Int,
    endHour: Int,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(2_000)),
        exit = fadeOut(tween(1_200)),
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = dimLevel.coerceIn(0.5f, 0.95f)))
        ) {
            val density = LocalDensity.current
            var clockSize by remember { mutableStateOf(IntSize.Zero) }
            val (fx, fy) = remember(minuteOfDay) { NightSchedule.clockDrift(minuteOfDay) }
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val x = (widthPx * fx - clockSize.width / 2f).coerceIn(0f, (widthPx - clockSize.width).coerceAtLeast(0f))
            val y = (heightPx * fy - clockSize.height / 2f).coerceIn(0f, (heightPx - clockSize.height).coerceAtLeast(0f))
            val time = String.format(Locale.getDefault(), "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset(x = with(density) { x.toDp() }, y = with(density) { y.toDp() })
                    .onSizeChanged { clockSize = it }
            ) {
                Text(
                    text = time,
                    color = NightClockColor.copy(alpha = 0.85f),
                    fontSize = 88.sp,
                    fontWeight = FontWeight.Light,
                )
                Text(
                    text = "Modo noche · hasta las %02d:00".format(Locale.getDefault(), endHour),
                    color = NightTextColor.copy(alpha = 0.6f),
                    fontSize = 14.sp,
                )
            }
        }
    }
}

/** Desplazamiento global anti burn-in (px) aplicado a todo el contenido. */
@Composable
fun rememberBurnInShift(enabled: Boolean, minuteOfDay: Int): Pair<Int, Int> {
    val maxShiftPx = with(LocalDensity.current) { 3.dp.roundToPx() }
    return remember(enabled, minuteOfDay, maxShiftPx) {
        if (enabled) NightSchedule.pixelShift(minuteOfDay, maxShiftPx) else 0 to 0
    }
}
