package com.dynamicframe.domain.model

enum class MediaSource {
    LOCAL,
    GOOGLE_PHOTOS,
    ONEDRIVE,
    NETWORK_SHARE
}

data class MediaItem(
    val id: String,
    val uri: String,
    val type: MediaType,
    val source: MediaSource,
    val name: String = "",
    val dateAdded: Long = 0L,
    /** Fecha de captura en ms epoch (MediaStore/EXIF); 0 si no se conoce. */
    val dateTaken: Long = 0L,
    val duration: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val albumId: String = "",
    val albumName: String = "",
    val thumbnailUri: String? = null
)

enum class MediaType {
    IMAGE, VIDEO
}

/** Qué tipos de archivo mostrar en el slideshow */
enum class MediaContentFilter {
    ALL, PHOTOS_ONLY, VIDEOS_ONLY;

    fun allows(type: MediaType): Boolean = when (this) {
        ALL -> true
        PHOTOS_ONLY -> type == MediaType.IMAGE
        VIDEOS_ONLY -> type == MediaType.VIDEO
    }
}

data class MediaAlbum(
    val id: String,
    val name: String,
    val source: MediaSource,
    val coverUri: String?,
    val itemCount: Int = 0
)

data class MusicTrack(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String = "Desconocido",
    val album: String = "",
    val duration: Long = 0L,
    val albumArtUri: String? = null
)

enum class MusicSourceType {
    LOCAL_FOLDER,
    DEVICE_LIBRARY,
    THEME,
    SPOTIFY,
    YOUTUBE
}

enum class MusicTheme {
    RELAX, ENERGETIC, CLASSIC, NATURE, AMBIENT
}

/** Comportamiento de la música de fondo cuando hay un video */
enum class VideoMusicBehavior {
    PAUSE,
    DUCK
}

/** Fondo letterbox en vídeos con modo dinámico o Paradise. */
enum class VideoDynamicBackdropMode {
    /** Miniatura + blur fijos (como las fotos). */
    STATIC,
    /** El fondo reproduce el vídeo difuminado en sincronía. */
    ANIMATED;

    fun displayName(): String = when (this) {
        STATIC -> "Fijo (como fotos)"
        ANIMATED -> "Animado (sigue el vídeo)"
    }
}

data class SlideshowConfig(
    val intervalSeconds: Int = 8,
    val transition: TransitionType = TransitionType.CROSSFADE,
    /** @deprecated Usar [photoShuffle] y [videoShuffle]. Se mantiene solo para migración. */
    val shuffle: Boolean = true,
    val photoShuffle: Boolean = true,
    val videoShuffle: Boolean = true,
    val loop: Boolean = true,
    val showClock: Boolean = true,
    val showDate: Boolean = true,
    val clockPosition: ClockPosition = ClockPosition.BOTTOM_RIGHT,
    val musicVolume: Float = 0.4f,
    val mediaVolume: Float = 1.0f,
    val muteVideoAudio: Boolean = false,
    val videoPlayFull: Boolean = true,
    /** Fondo dinámico/Paradise en vídeos: fijo o animado con el vídeo. */
    val videoDynamicBackdropMode: VideoDynamicBackdropMode = VideoDynamicBackdropMode.STATIC,
    val brightness: Float = 1.0f,
    val selectedAlbumIds: List<String> = emptyList(),
    val musicPlaylistId: String? = null,
    val autoStartOnBoot: Boolean = false,
    val screenSaverMode: Boolean = false,
    // Carpetas locales (SAF / file). Vacías = galería del dispositivo
    val photoFolderUris: List<String> = emptyList(),
    val videoFolderUris: List<String> = emptyList(),
    /** URIs desactivadas temporalmente sin borrar */
    val disabledPhotoFolderUris: Set<String> = emptySet(),
    val disabledVideoFolderUris: Set<String> = emptySet(),
    val disabledMusicFolderUris: Set<String> = emptySet(),
    val mediaContentFilter: MediaContentFilter = MediaContentFilter.ALL,
    // Música de fondo — múltiples fuentes activas
    val musicSourceTypes: Set<MusicSourceType> = setOf(MusicSourceType.DEVICE_LIBRARY),
    val musicFolderUris: List<String> = emptyList(),
    val musicTheme: MusicTheme = MusicTheme.RELAX,
    val spotifyPlaylistUrl: String = "",
    val youtubePlaylistUrl: String = "",
    val musicShuffle: Boolean = true,
    // Durante videos
    val videoMusicBehavior: VideoMusicBehavior = VideoMusicBehavior.DUCK,
    val duckedMusicVolume: Float = 0.08f,
    // Pantalla completa / reproducción
    val playbackShowClock: Boolean = true,
    val playbackShowOverlay: Boolean = true,
    val playbackImmersiveMode: Boolean = false,
    val transitionDurationMs: Int = 1400,
    // Ajuste pantalla TV (overscan / zoom)
    val showScreenBorder: Boolean = false,
    val uiScale: Float = 1.0f,
    /** Marco dorado estilo cuadro alrededor del slideshow */
    val showPictureFrame: Boolean = false,
    /** Borde rosa de zona segura solo en pantalla completa */
    val playbackShowSafeBorder: Boolean = false,
    /** Grosor del marco dorado en pantalla completa (0.5 = fino, 1.5 = grueso) */
    val playbackPictureFrameScale: Float = 1.0f,
    /** Zoom del contenido en pantalla completa (1.0 = borde a borde) */
    val playbackContentZoom: Float = 1.0f,
    /** Fondo detrás de fotos/vídeos (letterbox) */
    val playbackBackgroundType: PlaybackBackgroundType = PlaybackBackgroundType.BLACK,
    /** URI de imagen personalizada para fondo (si type = CUSTOM_IMAGE) */
    val playbackBackgroundImageUri: String = "",
    /** Estilo de interfaz (tema) de la pantalla de reproducción */
    val playbackTheme: PlaybackTheme = PlaybackTheme.AURORA_GLASS,
    /**
     * Tema global de la aplicación. [AppTheme.PARADISE] activa capas y UI Paradise
     * en visualizador (y futuras pantallas); [AppTheme.DEFAULT] conserva Memoria actual.
     */
    val appTheme: AppTheme = AppTheme.DEFAULT,
    // Modo noche (marco 24/7): ver [NightSchedule]
    val nightModeEnabled: Boolean = false,
    val nightStartHour: Int = 23,
    val nightEndHour: Int = 7,
    /** Opacidad de la capa negra en modo noche (0.5 = suave, 0.95 = casi apagado). */
    val nightDimLevel: Float = 0.85f,
    /** Mueve todo el contenido unos píxeles cada pocos minutos (anti burn-in OLED). */
    val antiBurnInShift: Boolean = true,
    /** Pie de foto con fecha, álbum y «hace X años». */
    val showPhotoCaption: Boolean = true,
    /** Al empezar, muestra primero las fotos de esta semana de años anteriores. */
    val memoriesFirst: Boolean = true,
    /** PIN de salón codificado (`PinCodec`); vacío = sin PIN. */
    val parentalPin: String = "",
    /** Primer arranque terminado (o instalación anterior a esta pantalla). */
    val onboardingCompleted: Boolean = false,
    /** Perfiles por hora (mañana / tarde / noche): ver [DayProfiles]. */
    val dayProfilesEnabled: Boolean = false,
    val dayProfiles: List<DayProfile> = DayProfiles.DEFAULTS,
    /** Encuadre inteligente: dos fotos verticales seguidas se muestran juntas en pantallas horizontales. */
    val pairPortraits: Boolean = true,
) {
    /** Compatibilidad: primera fuente activa, o DEVICE_LIBRARY si no hay ninguna */
    val musicSourceType: MusicSourceType
        get() = musicSourceTypes.firstOrNull() ?: MusicSourceType.DEVICE_LIBRARY

    /** Carpetas de fotos activas (excluye las desactivadas temporalmente) */
    fun activePhotoFolderUris(): List<String> =
        photoFolderUris.filter { it !in disabledPhotoFolderUris }

    /** Carpetas de vídeos activas */
    fun activeVideoFolderUris(): List<String> =
        videoFolderUris.filter { it !in disabledVideoFolderUris }

    /** Carpetas de música activas */
    fun activeMusicFolderUris(): List<String> =
        musicFolderUris.filter { it !in disabledMusicFolderUris }

}

/** Fondo visible en los márgenes cuando la foto no llena el marco */
enum class PlaybackBackgroundType {
    BLACK,
    DEMO_LAVENDER,
    DEMO_SUNSET,
    DEMO_MIDNIGHT,
    CUSTOM_IMAGE,
    /** Colores dominantes de la foto/vídeo + relleno blur en letterbox. */
    DYNAMIC,
}

/**
 * Estilo de interfaz de la pantalla de reproducción.
 * - [AURORA_GLASS]: glassmorphism unificado con HUD inferior (por defecto).
 * - [AMBIENT]: minimalismo cinematográfico, controles mínimos centrados.
 * - [GALLERY]: marco editorial tipo museo, riel lateral + placa de datos.
 * - [PARADISE]: capas blur + viñetas (sincronizado con [AppTheme.PARADISE]).
 */
enum class PlaybackTheme {
    AURORA_GLASS,
    AMBIENT,
    GALLERY,
    /** Capas blur + viñetas Paradise en pantalla completa (sincroniza con [AppTheme.PARADISE]). */
    PARADISE
}

/** Tema global de la app (Paradise vs apariencia Memoria por defecto). */
enum class AppTheme {
    DEFAULT,
    PARADISE
}

/** Paradise activo en pantalla completa (cualquiera de los dos selectores de Ajustes). */
fun SlideshowConfig.isParadiseActive(): Boolean =
    appTheme == AppTheme.PARADISE || playbackTheme == PlaybackTheme.PARADISE

enum class TransitionType {
    CROSSFADE,
    FADE,
    DISSOLVE,
    KEN_BURNS,
    BLUR_FADE,
    SLIDE_LEFT,
    SLIDE_RIGHT,
    SLIDE_UP,
    SLIDE_DOWN,
    ZOOM_IN,
    ZOOM_OUT,
    ROTATE,
    FLIP_HORIZONTAL,
    FLIP_VERTICAL,
    WIPE_LEFT,
    WIPE_RIGHT,
    DEPTH,
    STACK,
    PARALLAX,
    CUBE,
    NONE
}

enum class ClockPosition {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER
}

data class SlideshowState(
    val isPlaying: Boolean = false,
    val currentItem: MediaItem? = null,
    val nextItem: MediaItem? = null,
    val currentIndex: Int = 0,
    val totalItems: Int = 0,
    val allItems: List<MediaItem> = emptyList(),
    val playlistItems: List<MediaItem> = emptyList(),
    val isTransitioning: Boolean = false,
    /** Foto vertical que acompaña a [currentItem] en pareja (siguiente en la lista); `null` = sola. */
    val pairedItem: MediaItem? = null,
    /**
     * Contador que se incrementa en cada navegación. Permite reiniciar la
     * reproducción del MISMO vídeo (p. ej. bucle con un único vídeo) aunque la
     * URI no cambie, ya que el reproductor reacciona al cambio de este token.
     */
    val playToken: Int = 0,
    val error: String? = null
)

data class MusicPlayerState(
    val isPlaying: Boolean = false,
    val currentTrack: MusicTrack? = null,
    val playlist: List<MusicTrack> = emptyList(),
    val currentIndex: Int = 0,
    val volume: Float = 0.4f,
    val isShuffle: Boolean = true,
    val isDucked: Boolean = false
)
