package com.dynamicframe.domain.usecase

import com.dynamicframe.domain.model.AppUpdateDownload
import com.dynamicframe.domain.model.AppUpdateInfo
import com.dynamicframe.domain.model.AppVersionComparator
import com.dynamicframe.domain.repository.AppUpdateRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/** Resultado de buscar actualización: `null` = ya está en la última versión. */
class CheckAppUpdateUseCase @Inject constructor(
    private val repository: AppUpdateRepository,
) {
    val currentVersion: String get() = repository.currentVersion
    val isDebugBuild: Boolean get() = repository.isDebugBuild

    suspend operator fun invoke(): Result<AppUpdateInfo?> =
        repository.fetchLatestRelease().map { latest ->
            latest.takeIf { AppVersionComparator.isNewer(it.versionName, repository.currentVersion) }
        }
}

class DownloadAppUpdateUseCase @Inject constructor(
    private val repository: AppUpdateRepository,
) {
    operator fun invoke(info: AppUpdateInfo): Flow<AppUpdateDownload> = repository.download(info)
}

class InstallAppUpdateUseCase @Inject constructor(
    private val repository: AppUpdateRepository,
) {
    fun canInstall(): Boolean = repository.canInstallPackages()
    fun openPermissionSettings(): Result<Unit> = repository.openInstallPermissionSettings()
    operator fun invoke(filePath: String): Result<Unit> = repository.launchInstaller(filePath)
}
