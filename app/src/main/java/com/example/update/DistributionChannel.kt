package com.example.update

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig

enum class DistributionChannel {
    /** Installed via Google Play Store (uses Google Play In-App Updates API exclusively). */
    PLAY_STORE,
    /** Distributed independently outside Google Play (GitHub Releases standalone APK). */
    STANDALONE_APK
}

object DistributionChannelResolver {

    const val PLAY_STORE_PACKAGE_NAME = "com.android.vending"

    fun getInstallerPackageNameCompat(context: Context): String? {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(context.packageName)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Pure classifier based solely on actual installer metadata and build configuration.
     * Play Store installs always resolve to [DistributionChannel.PLAY_STORE] regardless of UI state.
     */
    fun classify(
        installerPackageName: String?,
        isStandaloneBuild: Boolean
    ): DistributionChannel {
        val installer = installerPackageName?.trim().orEmpty()
        if (installer.equals(PLAY_STORE_PACKAGE_NAME, ignoreCase = true)) {
            return DistributionChannel.PLAY_STORE
        }
        if (isStandaloneBuild) {
            return DistributionChannel.STANDALONE_APK
        }
        return DistributionChannel.STANDALONE_APK
    }

    fun isInstalledFromPlayStore(context: Context): Boolean {
        return getInstallerPackageNameCompat(context)
            ?.trim()
            .equals(PLAY_STORE_PACKAGE_NAME, ignoreCase = true)
    }

    fun resolve(context: Context): DistributionChannel {
        return classify(
            installerPackageName = getInstallerPackageNameCompat(context),
            isStandaloneBuild = BuildConfig.IS_STANDALONE_DISTRIBUTION
        )
    }

    /**
     * Checks whether the currently running APK's AndroidManifest actually declares
     * REQUEST_INSTALL_PACKAGES (only true in standalone distribution builds).
     */
    fun hasInstallPackagesManifestPermission(context: Context): Boolean {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            }
            info.requestedPermissions?.any {
                it == Manifest.permission.REQUEST_INSTALL_PACKAGES
            } == true
        } catch (_: Exception) {
            false
        }
    }
}
