package com.dynamicframe.domain.model

/** Versión publicada en GitHub Releases que puede instalarse sobre la actual. */
data class AppUpdateInfo(
    val versionName: String,
    val notes: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val releasePageUrl: String,
)

/** Progreso de descarga del APK de actualización. */
sealed interface AppUpdateDownload {
    /** [progress] 0..1, o `null` si el servidor no informa el tamaño. */
    data class InProgress(val progress: Float?) : AppUpdateDownload
    /** [filePath] ruta local del APK descargado. */
    data class Completed(val filePath: String) : AppUpdateDownload
}

/** Estado que muestra la UI de actualización. */
sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String) : AppUpdateState
    data class Available(val info: AppUpdateInfo) : AppUpdateState
    data class Downloading(val info: AppUpdateInfo, val progress: Float?) : AppUpdateState
    data class ReadyToInstall(val info: AppUpdateInfo, val filePath: String) : AppUpdateState
    data class NeedsInstallPermission(val info: AppUpdateInfo, val filePath: String) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

/** Compara versiones tipo `v0.1.97` / `0.1.97` sin depender de Android. */
object AppVersionComparator {
    fun parse(raw: String): List<Int> =
        raw.trim().removePrefix("v").removePrefix("V")
            .split(".", "-", "_")
            .mapNotNull { it.toIntOrNull() }

    /** `true` si [candidate] es estrictamente mayor que [current]. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate)
        val b = parse(current)
        if (a.isEmpty()) return false
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
