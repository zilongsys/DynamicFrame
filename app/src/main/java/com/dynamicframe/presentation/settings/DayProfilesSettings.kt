package com.dynamicframe.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Filter
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dynamicframe.domain.model.DayPeriod
import com.dynamicframe.domain.model.DayProfile
import com.dynamicframe.domain.model.DayProfiles
import com.dynamicframe.domain.model.MediaContentFilter
import com.dynamicframe.domain.model.SlideshowConfig
import kotlin.math.round

private fun DayPeriod.color(): Color = when (this) {
    DayPeriod.MORNING -> Color(0xFFF2B880)
    DayPeriod.AFTERNOON -> Color(0xFF7B4FD4)
    DayPeriod.EVENING -> Color(0xFF3A3344)
}

private fun hourLabel(hour: Int) = "%02d:00".format(hour)

/**
 * Perfiles por hora (sección Slideshow): interruptor general, barra del día y,
 * para la franja elegida, hora de inicio, qué mostrar, volumen y brillo.
 */
@Composable
fun DayProfilesSettings(
    config: SlideshowConfig,
    onConfigChange: (SlideshowConfig) -> Unit,
    onMediaChanged: () -> Unit,
) {
    SettingsSwitchItem(
        title = "Perfiles por hora",
        icon = Icons.Default.WbTwilight,
        checked = config.dayProfilesEnabled,
        note = "Mañana, tarde y noche con su propio contenido, volumen de música y brillo. El modo noche manda sobre los perfiles.",
        onCheckedChange = {
            onConfigChange(config.copy(dayProfilesEnabled = it))
            onMediaChanged()
        },
    )
    if (!config.dayProfilesEnabled) return

    val profiles = DayProfiles.normalize(config.dayProfiles)
    var selectedName by rememberSaveable { mutableStateOf(DayPeriod.MORNING.name) }
    val selected = profiles.first { it.period.name == selectedName }

    fun update(profile: DayProfile, reloadMedia: Boolean = false) {
        onConfigChange(config.copy(dayProfiles = DayProfiles.replace(profiles, profile)))
        if (reloadMedia) onMediaChanged()
    }

    DayProfilesTimeline(profiles)

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        profiles.forEach { profile ->
            FilterChip(
                selected = profile.period == selected.period,
                onClick = { selectedName = profile.period.name },
                label = { Text("${profile.period.label} · ${hourLabel(profile.startHour)}") },
            )
        }
    }

    val endHour = DayProfiles.endHourOf(profiles, selected)
    SettingsSliderItem(
        title = "${selected.period.label}: empieza a las",
        value = selected.startHour.toFloat(),
        valueRange = 0f..23f,
        steps = 22,
        valueLabel = hourLabel(selected.startHour),
        note = "Dura hasta las ${hourLabel(endHour)}, cuando empieza el siguiente perfil.",
        onValueChange = { update(selected.copy(startHour = round(it).toInt().coerceIn(0, 23))) },
    )
    SettingsDropdownItem(
        title = "Mostrar",
        icon = Icons.Default.Filter,
        currentValue = selected.contentFilter.displayName(),
        options = MediaContentFilter.entries.map { it.displayName() },
        note = "Qué se reproduce en esta franja (por ejemplo, solo fotos por la noche).",
        onSelect = { idx -> update(selected.copy(contentFilter = MediaContentFilter.entries[idx]), reloadMedia = true) },
    )
    SettingsSliderItem(
        title = "Volumen de la música",
        value = selected.musicVolume,
        valueRange = 0f..1f,
        steps = 9,
        valueLabel = "${(selected.musicVolume * 100).toInt()}%",
        note = "En esta franja sustituye al volumen general. El control de volumen de la reproducción también lo cambia.",
        onValueChange = { update(selected.copy(musicVolume = it)) },
    )
    SettingsSliderItem(
        title = "Brillo",
        value = selected.brightness,
        valueRange = DayProfiles.MIN_BRIGHTNESS..1f,
        steps = 5,
        valueLabel = "${(selected.brightness * 100).toInt()}%",
        note = "Atenúa las fotos y vídeos en esta franja (100 % = sin atenuar).",
        onValueChange = { update(selected.copy(brightness = it)) },
    )
}

/** Barra de 24 h con el color de cada franja y su hora de inicio debajo. */
@Composable
private fun DayProfilesTimeline(profiles: List<DayProfile>) {
    val sorted = profiles.sortedBy { it.startHour }
    // Tramos de 00:00 a 24:00: antes del primer inicio sigue la última franja del día anterior.
    val segments = buildList {
        val first = sorted.first()
        if (first.startHour > 0) add(sorted.last().period to first.startHour)
        sorted.forEachIndexed { i, p ->
            val end = sorted.getOrNull(i + 1)?.startHour ?: 24
            add(p.period to (end - p.startHour))
        }
    }.filter { it.second > 0 }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            segments.forEach { (period, hours) ->
                Box(
                    Modifier
                        .weight(hours.toFloat())
                        .fillMaxHeight()
                        .background(period.color())
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("00:00", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            sorted.forEach { p ->
                Text(
                    "${p.period.label} ${hourLabel(p.startHour)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
            }
            Text("24:00", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        }
    }
}
