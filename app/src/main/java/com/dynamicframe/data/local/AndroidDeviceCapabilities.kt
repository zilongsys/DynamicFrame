package com.dynamicframe.data.local

import android.os.Build
import com.dynamicframe.domain.repository.DeviceCapabilities
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidDeviceCapabilities @Inject constructor() : DeviceCapabilities {
    override val supportsLiveBlur: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}
