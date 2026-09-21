package com.nandu.harmonix.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing

/**
 * Shimmering placeholder for a track row — a 48dp artwork square + a title and subtitle
 * bar. Use [TrackListSkeleton] to fill a loading list instead of a lone spinner.
 */
@Composable
fun TrackRowSkeleton(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(AppRadius.sm)).shimmer())
        Spacer(Modifier.width(AppSpacing.md))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.62f).height(13.dp).clip(RoundedCornerShape(4.dp)).shimmer())
            Spacer(Modifier.height(7.dp))
            Box(Modifier.fillMaxWidth(0.4f).height(11.dp).clip(RoundedCornerShape(4.dp)).shimmer())
        }
    }
}

/** [count] stacked [TrackRowSkeleton]s — a full shimmering loading list. */
@Composable
fun TrackListSkeleton(count: Int = 8, modifier: Modifier = Modifier) {
    Column(modifier) {
        repeat(count) { TrackRowSkeleton() }
    }
}
