package com.nandu.harmonix.ui.importer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Collects free Spotify developer Client ID/Secret so link imports can pull 200–1000+ songs
 * via the Web API. Ports `_showSpotifyApiKeyDialog`. Values are held only in the settings
 * store (empty by default); the secret field is masked.
 */
@Composable
fun SpotifyKeyDialog(
    onDismiss: () -> Unit,
    onSave: (id: String, secret: String) -> Unit,
) {
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HarmonixColors.SurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Key, null, tint = HarmonixColors.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text("Spotify API Credentials", color = HarmonixColors.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    "Spotify limits unauthenticated links to 100 songs. To automatically fetch 200–1000+ songs from your links, create a free app at developer.spotify.com and enter your keys below:",
                    color = HarmonixColors.Subtle, fontSize = 12.sp,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = id, onValueChange = { id = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Client ID", color = HarmonixColors.Subtle, fontSize = 12.sp) },
                    singleLine = true, shape = RoundedCornerShape(10.dp),
                    colors = dialogFieldColors(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = secret, onValueChange = { secret = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Client Secret", color = HarmonixColors.Subtle, fontSize = 12.sp) },
                    singleLine = true, shape = RoundedCornerShape(10.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    colors = dialogFieldColors(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(id, secret) }) {
                Text("Save & Enable", color = HarmonixColors.Accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = HarmonixColors.Subtle) }
        },
    )
}

@Composable
private fun dialogFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = HarmonixColors.White40.copy(alpha = 0.05f),
    unfocusedContainerColor = HarmonixColors.White40.copy(alpha = 0.05f),
    focusedTextColor = HarmonixColors.White,
    unfocusedTextColor = HarmonixColors.White,
    cursorColor = HarmonixColors.Accent,
    focusedIndicatorColor = HarmonixColors.Accent.copy(alpha = 0.6f),
    unfocusedIndicatorColor = HarmonixColors.White40.copy(alpha = 0.12f),
)
