package com.dynamicframe.presentation.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.ui.theme.safeClickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicframe.presentation.common.TvPickerChip
import com.dynamicframe.presentation.common.TvPickerChipStyle
import com.dynamicframe.domain.model.*
import com.dynamicframe.presentation.browser.FolderBrowserDialog
import com.dynamicframe.presentation.browser.StoragePicker
import com.dynamicframe.presentation.permissions.MediaPermissionDeniedBanner
import com.dynamicframe.presentation.security.ParentalPinSettingsItem
import com.dynamicframe.presentation.update.AppUpdateSettingsItem
import com.dynamicframe.ui.theme.NostalgiaActionButton
import com.dynamicframe.ui.theme.TvStepperChip
import com.dynamicframe.ui.theme.PlaybackLetterboxBackground
import com.dynamicframe.ui.theme.displayName as playbackBackgroundDisplayName
import com.dynamicframe.ui.theme.AppVersionLabel
import com.dynamicframe.ui.theme.MemoriaLine
import com.dynamicframe.ui.theme.MemoriaPurple
import com.dynamicframe.ui.theme.ShuffleIcon

// Textos visibles de cada opción de configuración.

// ── Extensiones de display ────────────────────────────────────────────────────

fun TransitionType.displayName() = when (this) {
    TransitionType.CROSSFADE -> "Fundido suave (recomendado)"
    TransitionType.FADE -> "Fundido clásico"
    TransitionType.DISSOLVE -> "Disolvencia lenta"
    TransitionType.KEN_BURNS -> "Ken Burns (zoom lento)"
    TransitionType.BLUR_FADE -> "Fundido con zoom"
    TransitionType.SLIDE_LEFT -> "Deslizar izquierda"
    TransitionType.SLIDE_RIGHT -> "Deslizar derecha"
    TransitionType.SLIDE_UP -> "Deslizar arriba"
    TransitionType.SLIDE_DOWN -> "Deslizar abajo"
    TransitionType.ZOOM_IN -> "Zoom acercar"
    TransitionType.ZOOM_OUT -> "Zoom alejar"
    TransitionType.ROTATE -> "Rotación suave"
    TransitionType.FLIP_HORIZONTAL -> "Volteo horizontal"
    TransitionType.FLIP_VERTICAL -> "Volteo vertical"
    TransitionType.WIPE_LEFT -> "Barrido izquierda"
    TransitionType.WIPE_RIGHT -> "Barrido derecha"
    TransitionType.DEPTH -> "Profundidad 3D"
    TransitionType.STACK -> "Apilado"
    TransitionType.PARALLAX -> "Parallax"
    TransitionType.CUBE -> "Cubo"
    TransitionType.NONE -> "Sin transición"
}

/** Etiqueta corta para chips del panel álbum activo. */
fun TransitionType.dashboardLabel(): String = when (this) {
    TransitionType.CROSSFADE -> "Fundido"
    TransitionType.FADE -> "Clásico"
    TransitionType.DISSOLVE -> "Disol."
    TransitionType.KEN_BURNS -> "Ken Burns"
    TransitionType.BLUR_FADE -> "Zoom"
    TransitionType.SLIDE_LEFT -> "← Izq."
    TransitionType.SLIDE_RIGHT -> "→ Der."
    TransitionType.SLIDE_UP -> "↑"
    TransitionType.SLIDE_DOWN -> "↓"
    TransitionType.ZOOM_IN -> "Zoom +"
    TransitionType.ZOOM_OUT -> "Zoom -"
    TransitionType.ROTATE -> "Girar"
    TransitionType.FLIP_HORIZONTAL -> "Flip H"
    TransitionType.FLIP_VERTICAL -> "Flip V"
    TransitionType.WIPE_LEFT -> "Wipe ←"
    TransitionType.WIPE_RIGHT -> "Wipe →"
    TransitionType.DEPTH -> "3D"
    TransitionType.STACK -> "Pila"
    TransitionType.PARALLAX -> "Parallax"
    TransitionType.CUBE -> "Cubo"
    TransitionType.NONE -> "Ninguna"
}

fun ClockPosition.displayName() = when (this) {
    ClockPosition.TOP_LEFT -> "Arriba izquierda"
    ClockPosition.TOP_RIGHT -> "Arriba derecha"
    ClockPosition.BOTTOM_LEFT -> "Abajo izquierda"
    ClockPosition.BOTTOM_RIGHT -> "Abajo derecha"
    ClockPosition.CENTER -> "Centro"
}

fun MediaContentFilter.displayName() = when (this) {
    MediaContentFilter.ALL -> "Fotos y videos"
    MediaContentFilter.PHOTOS_ONLY -> "Solo fotos"
    MediaContentFilter.VIDEOS_ONLY -> "Solo videos"
}

fun MusicSourceType.displayName() = when (this) {
    MusicSourceType.LOCAL_FOLDER -> "Carpeta local"
    MusicSourceType.DEVICE_LIBRARY -> "Biblioteca del dispositivo"
    MusicSourceType.THEME -> "Tema / ambiente"
    MusicSourceType.SPOTIFY -> "Spotify"
    MusicSourceType.YOUTUBE -> "YouTube"
}

fun MusicTheme.displayName() = when (this) {
    MusicTheme.RELAX -> "Relajante"
    MusicTheme.ENERGETIC -> "Energético"
    MusicTheme.CLASSIC -> "Clásico"
    MusicTheme.NATURE -> "Naturaleza"
    MusicTheme.AMBIENT -> "Ambiente"
}

fun VideoMusicBehavior.displayName() = when (this) {
    VideoMusicBehavior.PAUSE -> "Pausar música"
    VideoMusicBehavior.DUCK -> "Bajar volumen"
}

fun PlaybackTheme.playbackThemeDisplayName() = when (this) {
    PlaybackTheme.AURORA_GLASS -> "Aurora Glass (recomendado)"
    PlaybackTheme.AMBIENT -> "Ambiente (minimalista)"
    PlaybackTheme.GALLERY -> "Galería (museo)"
    PlaybackTheme.PARADISE -> "Paradise (fondo blur)"
}

fun AppTheme.appThemeDisplayName() = when (this) {
    AppTheme.DEFAULT -> "Memoria (clásico)"
    AppTheme.PARADISE -> "Paradise (inmersivo)"
}

/**
 * Chip de carpeta con toggle activar/desactivar y botón papelera navegable por separado.
 * En TV ambos controles son accesibles con D-pad (focusGroup exterior).
 */
