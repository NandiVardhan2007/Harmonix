@file:OptIn(ExperimentalMaterial3Api::class)

package com.nandu.harmonix.ui.screens.settings

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.navigation.NavController
import com.nandu.harmonix.LocalPlayerAwareWindowInsets
import com.nandu.harmonix.R
import com.nandu.harmonix.utils.AppIconType
import com.nandu.harmonix.utils.IconUtils
import kotlinx.coroutines.launch

@Composable
fun AppIconSettingsScreen(
  navController: NavController,
  activity: Activity,
  snackbarHostState: SnackbarHostState,
) {
  var appIconType by remember { mutableStateOf(IconUtils.getIconType(activity)) }
  val scope = rememberCoroutineScope()

  fun handleIconChange(iconType: AppIconType) {
    if (appIconType == iconType) return
    IconUtils.setIcon(activity, iconType)
    appIconType = iconType
    scope.launch { snackbarHostState.showSnackbar("Launcher icon updated") }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.surface,
    topBar = {
      TopAppBar(
        title = { Text("App Icon", fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = { navController.navigateUp() }) {
            Icon(painter = painterResource(R.drawable.arrow_back), contentDescription = "Back")
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
  ) { innerPadding ->
    val icons =
      listOf(
        AppIconOption(
          AppIconType.DEFAULT,
          "Harmonix Default",
          "Classic purple Harmonix adaptive launcher icon",
          R.mipmap.ic_launcher,
        ),
        AppIconOption(
          AppIconType.ICE_GLASS,
          "Ice Glass",
          "Translucent liquid glass prism over midnight indigo",
          R.mipmap.ic_logo_ice_glass,
        ),
        AppIconOption(
          AppIconType.CHALK,
          "Chalk",
          "Minimalist chalk white emblem on matte obsidian",
          R.mipmap.ic_logo_chalk,
        ),
        AppIconOption(
          AppIconType.INK,
          "Ink",
          "Pure monochrome ink emblem on soft warm paper",
          R.mipmap.ic_logo_ink,
        ),
        AppIconOption(
          AppIconType.VERMILION,
          "Vermilion",
          "Vibrant crimson-orange mark over deep plum",
          R.mipmap.ic_logo_vermilion,
        ),
        AppIconOption(
          AppIconType.ULTRAMARINE,
          "Ultramarine",
          "Electric cobalt blue mark on crisp ice lavender",
          R.mipmap.ic_logo_ultramarine,
        ),
        AppIconOption(
          AppIconType.PISTACHIO,
          "Pistachio",
          "Fresh neon lime silhouette on deep pine green",
          R.mipmap.ic_logo_pistachio,
        ),
        AppIconOption(
          AppIconType.LAGOON,
          "Lagoon",
          "Mint-to-cerulean ocean gradient on deep petrol",
          R.mipmap.ic_logo_lagoon,
        ),
        AppIconOption(
          AppIconType.SUNSET,
          "Sunset",
          "Warm amber-coral glow on deep burgundy",
          R.mipmap.ic_logo_sunset,
        ),
        AppIconOption(
          AppIconType.ORCHID,
          "Orchid",
          "Soft violet-magenta gradient on royal purple",
          R.mipmap.ic_logo_orchid,
        ),
        AppIconOption(
          AppIconType.COPPER,
          "Copper",
          "Burnished rose-gold finish on espresso slate",
          R.mipmap.ic_logo_copper,
        ),
        AppIconOption(
          AppIconType.GLACIER,
          "Glacier",
          "Frost-cyan crystalline sheen on ocean slate",
          R.mipmap.ic_logo_glacier,
        ),
        AppIconOption(
          AppIconType.MIDNIGHT,
          "Midnight",
          "Soft periwinkle twilight glow on deep navy",
          R.mipmap.ic_logo_midnight,
        ),
      )

    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.surface)
          .verticalScroll(rememberScrollState())
          .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
          )
          .padding(innerPadding)
          .padding(horizontal = 16.dp),
    ) {
      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = "Choose your launcher icon",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
      )

      Column(modifier = Modifier.fillMaxWidth()) {
        icons.forEachIndexed { index, option ->
          val shape =
            when {
              icons.size == 1 -> RoundedCornerShape(24.dp)
              index == 0 ->
                RoundedCornerShape(
                  topStart = 24.dp,
                  topEnd = 24.dp,
                  bottomStart = 4.dp,
                  bottomEnd = 4.dp,
                )
              index == icons.size - 1 ->
                RoundedCornerShape(
                  topStart = 4.dp,
                  topEnd = 4.dp,
                  bottomStart = 24.dp,
                  bottomEnd = 24.dp,
                )
              else -> RoundedCornerShape(4.dp)
            }

          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            colors =
              CardDefaults.cardColors(
                containerColor =
                  if (appIconType == option.type)
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                  else MaterialTheme.colorScheme.surfaceContainerHigh,
              ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            AppIconRow(
              option = option,
              isSelected = (appIconType == option.type),
              onClick = { handleIconChange(option.type) },
            )
          }

          if (index < icons.size - 1) {
            Spacer(modifier = Modifier.height(2.dp))
          }
        }
      }

      Spacer(
        modifier =
          Modifier.windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom),
          ),
      )
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

data class AppIconOption(
  val type: AppIconType,
  val title: String,
  val description: String,
  val iconRes: Int,
)

@Composable
fun AppIconRow(option: AppIconOption, isSelected: Boolean, onClick: () -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val context = LocalContext.current
    val bitmap =
      remember(option.iconRes) {
        val drawable = ContextCompat.getDrawable(context, option.iconRes)
        drawable?.toBitmap(width = 192, height = 192)?.asImageBitmap()
      }

    Box(
      modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
      contentAlignment = Alignment.Center,
    ) {
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = null,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
        )
      }
    }

    Spacer(modifier = Modifier.width(20.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = option.title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = option.description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(modifier = Modifier.width(8.dp))
    RadioButton(selected = isSelected, onClick = onClick)
  }
}
