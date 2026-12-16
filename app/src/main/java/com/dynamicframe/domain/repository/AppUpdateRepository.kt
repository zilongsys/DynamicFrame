package com.dynamicframe.domain.repository

import com.dynamicframe.domain.model.AppUpdateDownload
import com.dynamicframe.domain.model.AppUpdateInfo
import kotlinx.coroutines.flow.Flow

/** Actualización de la app desde GitHub Releases (sin Play Store). */
interface AppUpdateRepository {
    /** Versión instalada, p. ej. `0.1.98`. */
    val currentVersion: String

    /** `true` en builds debug: instalan otro paquete (`.debug`), la actualización es la app release. */
    val isDebugBuild: Boolean

    /** Última versión publicada para este flavor (tv / mobile). */
    suspend fun fetchLatestRelease(): Result<AppUpdateInfo>

    /** Descarga el APK a la caché de la app emitiendo progreso. */
    fun download(info: AppUpdateInfo): Flow<AppUpdateDownload>

    /** Android 8+: el usuario debe permitir «instalar apps desconocidas» para esta app. */
    fun canInstallPackages(): Boolean

    /** Abre la pantalla del sistema para conceder el permiso de instalación. */
    fun openInstallPermissionSettings(): Result<Unit>

    /** Lanza el instalador del sistema con el APK descargado. */
    fun launchInstaller(filePath: String): Result<Unit>
}
