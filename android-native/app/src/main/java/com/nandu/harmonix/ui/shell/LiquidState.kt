package com.nandu.harmonix.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class LiquidState

class LiquidScope {
    var shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
    var frost: Dp = 0.dp
    var refraction: Float = 0f
    var curve: Float = 0f
    var edge: Float = 0f
    var dispersion: Float = 0f
    var saturation: Float = 1f
    var tint: Color = Color.Transparent
}

@Composable
fun rememberLiquidState(): LiquidState = remember { LiquidState() }

fun Modifier.liquid(state: LiquidState, block: LiquidScope.() -> Unit = {}): Modifier = this
fun Modifier.liquefiable(state: LiquidState): Modifier = this
