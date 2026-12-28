package com.kitsumed.shizucallrecorder.integrations.shizuku

import android.content.pm.PackageInfo
import com.kitsumed.shizucallrecorder.BuildConfig

/**
 * FORK: the version Shizuku compares to decide whether a user service that is still running may be reused.
 *
 * Test builds all share one version code, so after an update the previous build's code could keep running. For them
 * the install time is used instead, which makes Shizuku replace the service after every install.
 */
internal fun PackageInfo.userServiceVersion(): Int =
    if (BuildConfig.DEBUG) (lastUpdateTime / 1_000L).toInt() else longVersionCode.toInt()
