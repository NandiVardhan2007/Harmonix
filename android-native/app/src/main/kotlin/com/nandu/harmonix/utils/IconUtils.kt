package com.nandu.harmonix.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppIconType(val value: Int) {
  DEFAULT(0),
}

object IconUtils {
  fun setIcon(context: Context, @Suppress("UNUSED_PARAMETER") iconType: AppIconType) {
    val pm = context.packageManager
    val defaultAlias = ComponentName(context, "com.nandu.harmonix.MainActivityAlias")
    pm.setComponentEnabledSetting(
      defaultAlias,
      PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
      PackageManager.DONT_KILL_APP,
    )
  }

  fun getIconType(context: Context): AppIconType {
    return AppIconType.DEFAULT
  }
}
