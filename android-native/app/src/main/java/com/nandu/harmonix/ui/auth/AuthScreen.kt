package com.nandu.harmonix.ui.auth

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.jsonArray
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun AuthScreen(onBack: () -> Unit, vm: AuthViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val exportJson = vm.state.value.exportJson
        if (uri != null && exportJson != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(exportJson.toByteArray()) }
        }
        vm.clearExport()
    }
    LaunchedEffect(state.oauthUrl) {
        state.oauthUrl?.let { url ->
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
            vm.clearOAuthUrl()
        }
    }
    LaunchedEffect(state.exportJson) {
        if (state.exportJson != null) exportFile.launch("Harmonix-account-export.json")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack) { Text("←  Settings") }
            Text("Harmonix account", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text("Sign in to approve desktop devices and manage your trusted sessions.")
        }
        if (state.user == null) {
            item {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (state.mode) {
                            AuthMode.SIGNUP_OTP -> Text("Confirm your email")
                            AuthMode.RECOVERY_OTP -> Text("Reset password")
                            else -> Text(if (state.mode == AuthMode.SIGN_UP) "Create account" else "Sign in")
                        }
                        if (state.mode != AuthMode.SIGNUP_OTP) {
                            OutlinedTextField(state.email, vm::setEmail, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        } else Text(state.email)
                        if (state.mode == AuthMode.SIGN_IN || state.mode == AuthMode.SIGN_UP || state.mode == AuthMode.RECOVERY_OTP) {
                            OutlinedTextField(state.password, vm::setPassword, label = { Text(if (state.mode == AuthMode.RECOVERY_OTP) "New password" else "Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                        }
                        if (state.mode == AuthMode.SIGNUP_OTP || state.mode == AuthMode.RECOVERY_OTP) {
                            OutlinedTextField(state.otp, vm::setOtp, label = { Text("Email code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        state.error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
                        state.message?.let { Text(it) }
                        Button(onClick = vm::submit, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
                            if (state.loading) CircularProgressIndicator() else Text(when (state.mode) {
                                AuthMode.SIGN_UP -> "Create account"
                                AuthMode.SIGNUP_OTP -> "Confirm email"
                                AuthMode.RECOVERY_OTP -> "Update password"
                                else -> "Sign in"
                            })
                        }
                        if (state.mode == AuthMode.SIGN_IN) {
                            OutlinedButton(onClick = vm::beginGoogleOAuth, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) { Text("Continue with Google") }
                            TextButton(onClick = vm::requestReset) { Text("Forgot password?") }
                            TextButton(onClick = { vm.setMode(AuthMode.SIGN_UP) }) { Text("Create an account") }
                        } else if (state.mode == AuthMode.SIGN_UP) {
                            TextButton(onClick = { vm.setMode(AuthMode.SIGN_IN) }) { Text("I already have an account") }
                        }
                    }
                }
            }
        } else {
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(state.user!!.email, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                        Text("This Android device is trusted. You can keep using Harmonix when offline.")
                        if (Build.VERSION.SDK_INT >= 33) {
                            OutlinedButton(onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Enable desktop approval notifications")
                            }
                        }
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text("Cloud sync")
                                Text("Optional. Preview changes before they are applied.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = state.syncEnabled, onCheckedChange = vm::setSyncEnabled)
                        }
                        if (state.syncEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = vm::previewSync, enabled = !state.loading) { Text("Preview sync") }
                                state.syncPreview?.let { preview ->
                                    Button(onClick = vm::applySync, enabled = !state.loading) { Text("Apply preview") }
                                }
                            }
                            state.syncPreview?.let { preview ->
                                Text("Preview: ${preview.doc["likes"]?.jsonArray?.size ?: 0} likes, ${preview.doc["playlists"]?.jsonArray?.size ?: 0} playlists, ${preview.doc["history"]?.jsonArray?.size ?: 0} history entries.")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = vm::exportAccount, enabled = !state.loading) { Text("Export account data") }
                            TextButton(onClick = vm::requestDeleteAccount, enabled = !state.loading) { Text("Delete account") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = vm::refreshDevices) { Text("Refresh") }
                            TextButton(onClick = vm::signOut) { Text("Sign out") }
                        }
                        state.error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
                        state.message?.let { Text(it) }
                    }
                }
            }
            item { Text("Pending desktop sign-ins", style = androidx.compose.material3.MaterialTheme.typography.titleLarge) }
            if (state.requests.isEmpty()) item { Text("No pending sign-in requests.") }
            items(state.requests, key = { it.id }) { request ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(request.device_name, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                        Text("Requested ${request.created_at}")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.approve(request.id) }) { Text("Approve") }
                            OutlinedButton(onClick = { vm.deny(request.id) }) { Text("Deny") }
                        }
                    }
                }
            }
            item { HorizontalDivider(); Text("Linked devices", style = androidx.compose.material3.MaterialTheme.typography.titleLarge) }
            if (state.sessions.isEmpty()) item { Text("No linked sessions found.") }
            items(state.sessions, key = { it.id }) { session ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(session.device_name)
                        Text("${session.device_type} · ${session.last_seen_at ?: "Active"}", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    }
                    Text("Revoke", modifier = Modifier.clickable { vm.revoke(session.id) }.padding(8.dp))
                }
            }
        }
    }
    if (state.confirmDeleteAccount) {
        AlertDialog(
            onDismissRequest = vm::cancelDeleteAccount,
            title = { Text("Delete Harmonix account?") },
            text = { Text("This deletes your cloud account data. Your local library and downloads stay on this device.") },
            confirmButton = { TextButton(onClick = vm::deleteAccount) { Text("Delete account") } },
            dismissButton = { TextButton(onClick = vm::cancelDeleteAccount) { Text("Cancel") } },
        )
    }
}
