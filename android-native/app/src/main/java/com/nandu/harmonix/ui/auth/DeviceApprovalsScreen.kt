package com.nandu.harmonix.ui.auth

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel

/** Approval inbox entry point used by the FCM notification deep link. */
@Composable
fun DeviceApprovalsScreen(onBack: () -> Unit, vm: AuthViewModel = hiltViewModel()) {
    AuthScreen(onBack = onBack, vm = vm)
}
