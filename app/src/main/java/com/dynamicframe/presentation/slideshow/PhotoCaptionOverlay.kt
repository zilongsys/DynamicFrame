package com.dynamicframe.presentation.slideshow

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dynamicframe.domain.model.ClockPosition
import com.dynamicframe.domain.model.PhotoCaption
import com.dynamicframe.presentation.device.LocalDeviceProfile

/** Ámbar cálido para «Hace X años»: destaca sobre fotos sin competir con el reloj. */
val MemoryLabelColor = Color(0xFFFFD08A)

private val CaptionShadow = Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(0f, 2f), blurRadius = 8f)

/** Línea de detalle: «14 de julio de 2019 · Vacaciones». */
fun PhotoCaption.detailLine(): String? =
    listOfNotNull(date, place).joinToString(" · ").takeIf { it.isNotEmpty() }

/** Esquina inferior libre: la contraria al reloj si este está abajo a la izquierda. */
fun photoCaptionAlignment(clockVisible: Boolean, clockPosition: ClockPosition): Alignment =
    if (clockVisible && clockPosition == ClockPosition.BOTTOM_LEFT) Alignment.BottomEnd else Alignment.BottomStart

/**
 * Pie de foto discreto para los temas Aurora, Galería y Ambiente.
 * Cambia con un fundido al pasar de foto; se oculta si no hay fecha ni álbum útil.
 */
@Composable
fun PhotoCaptionOverlay(
    caption: PhotoCaption?,
    visible: Boolean,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalDeviceProfile.current.isTv
    AnimatedVisibility(
        visible = visible && caption != null,
        enter = fadeIn(tween(500)),
        exit = fadeOut(tween(400)),
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = caption,
            transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(300)) },
            label = "photoCaption",
        ) { current ->
            if (current == null) return@AnimatedContent
            Column(
                horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.widthIn(max = if (isTv) 560.dp else 320.dp),
            ) {
                current.memoryLabel?.let { label ->
                    Text(
                        text = label,
                        color = Color(0xFF2A1A05),
                        fontSize = if (isTv) 15.sp else 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MemoryLabelColor.copy(alpha = 0.92f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                current.detailLine()?.let { line ->
                    Text(
                        text = line,
                        style = TextStyle(shadow = CaptionShadow),
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = if (isTv) 18.sp else 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
