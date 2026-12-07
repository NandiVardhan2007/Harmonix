package com.nandu.harmonix.utils

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.content.pm.PackageManager

enum class AppIconType(val value: Int, val alias: String) {
  DEFAULT(0, "MainActivityAlias"),
  ICE_GLASS(1, "MainActivityAliasIceGlass"),
  CHALK(2, "MainActivityAliasChalk"),
  INK(3, "MainActivityAliasInk"),
  VERMILION(4, "MainActivityAliasVermilion"),
  ULTRAMARINE(5, "MainActivityAliasUltramarine"),
  PISTACHIO(6, "MainActivityAliasPistachio"),
  LAGOON(7, "MainActivityAliasLagoon"),
  SUNSET(8, "MainActivityAliasSunset"),
  ORCHID(9, "MainActivityAliasOrchid"),
  COPPER(10, "MainActivityAliasCopper"),
  GLACIER(11, "MainActivityAliasGlacier"),
  MIDNIGHT(12, "MainActivityAliasMidnight"),
}

object IconUtils {
  private fun component(context: Context, type: AppIconType) =
    ComponentName(context, "com.nandu.harmonix." + type.alias)

  fun setIcon(context: Context, iconType: AppIconType) {
    val pm = context.packageManager
    val changes = (listOf(iconType) + AppIconType.entries.filter { it != iconType }).map { type ->
      val state = if (type == iconType) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
      component(context, type) to state
    }.filter { (alias, state) -> pm.getComponentEnabledSetting(alias) != state }
    if (changes.isEmpty()) return
    if (Build.VERSION.SDK_INT >= 33) {
      pm.setComponentEnabledSettings(changes.map { (alias, state) ->
        PackageManager.ComponentEnabledSetting(alias, state, PackageManager.DONT_KILL_APP)
      })
    } else {
      // Enable the destination first on systems without atomic alias updates.
      changes.forEach { (alias, state) ->
        pm.setComponentEnabledSetting(alias, state, PackageManager.DONT_KILL_APP)
      }
    }
  }

  fun getIconType(context: Context): AppIconType =
    AppIconType.entries.firstOrNull {
      context.packageManager.getComponentEnabledSetting(component(context, it)) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    } ?: AppIconType.DEFAULT
}
