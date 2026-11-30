package com.nandu.harmonix.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

import androidx.compose.foundation.layout.Box
import com.nandu.harmonix.ui.shell.LiquidNavigationBar
import com.nandu.harmonix.ui.shell.LiquidNavigationItem
import com.nandu.harmonix.ui.shell.LiquidNavigationStyle
import com.nandu.harmonix.ui.shell.rememberLiquidState

/**
 * Liquid Glass Floating Navigation Dock.
 * Direct port of the LastWave fluid liquid navigation dock with elastic lens scrubbing,
 * spring inertia, and convex bubble highlights.
 */
@Composable
fun HarmonixNavBar(
    current: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = remember {
        TopLevelDestination.entries.map {
            LiquidNavigationItem(
                label = it.label,
                icon = it.selectedIcon,
            )
        }
    }
    val selectedIndex = TopLevelDestination.entries.indexOf(current).coerceAtLeast(0)
    val liquidState = rememberLiquidState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        LiquidNavigationBar(
            liquidState = liquidState,
            items = items,
            selectedIndex = selectedIndex,
            onSelect = { onSelect(TopLevelDestination.entries[it]) },
            onScrubSelect = { onSelect(TopLevelDestination.entries[it]) },
            style = LiquidNavigationStyle.Tabs,
        )
    }
}

@Composable
private fun NavBarTab(
    dest: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Smooth grey↔white crossfade instead of an instant tint swap.
    val tint by animateColorAsState(
        targetValue = if (selected) HarmonixColors.White else HarmonixColors.Gray50,
        label = "navTint",
    )
    // Icon springs with a small pop the moment its tab becomes active.
    val pop = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            pop.snapTo(0.82f)
            pop.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium))
        }
    }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            )
            .padding(vertical = AppSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
            contentDescription = dest.label,
            tint = tint,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = dest.label,
            color = tint,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        )
    }
}
