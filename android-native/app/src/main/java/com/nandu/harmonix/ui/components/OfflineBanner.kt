package com.nandu.harmonix.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Slim strip shown at the top of the content area whenever the device has no validated
 * internet. Tells the user why network content isn't loading and that downloads still
 * play. Collapses (height + fade) when connectivity returns.
 */
@Composable
fun OfflineBanner(
    vm: ConnectivityViewModel = hiltViewModel(),
) {
    val online by vm.isOnline.collectAsStateWithLifecycle()
    val forced by vm.forcedOffline.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = !online,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HarmonixColors.SurfaceHi)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = HarmonixColors.Subtle,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (forced) "Offline mode on — playing downloads only"
                else "You're offline — playing downloads only",
                color = HarmonixColors.Subtle,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
