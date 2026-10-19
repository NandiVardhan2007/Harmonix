package com.nandu.harmonix.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

private const val DEFAULT_UPI_ID = "7337419275-2@ybl"
private const val DEFAULT_PAYEE_NAME = "Nandi Vardhan"
private const val GITHUB_SPONSORS_URL = "https://github.com/NandiVardhan2007"
private const val BUY_ME_A_COFFEE_URL = "https://buymeacoffee.com/nandivardhan"

private data class QuickUpiApp(
    val name: String,
    val packageName: String,
)

private val QUICK_UPI_APPS = listOf(
    QuickUpiApp("PhonePe", "com.phonepe.app"),
    QuickUpiApp("Google Pay", "com.google.android.apps.nbu.paisa.user"),
    QuickUpiApp("Paytm", "net.one97.paytm"),
    QuickUpiApp("BHIM", "in.org.npci.upiapp"),
    QuickUpiApp("CRED", "com.dreamplug.androidapp"),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SupportHarmonixSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedAmount by remember { mutableStateOf("50") }
    var customAmount by remember { mutableStateOf("") }
    var isCustomSelected by remember { mutableStateOf(false) }

    val presetAmounts = listOf(
        "20" to "☕ Chai (₹20)",
        "50" to "☕ Coffee (₹50)",
        "100" to "🍕 Snack (₹100)",
        "250" to "🚀 Supporter (₹250)",
        "500" to "🏆 Champion (₹500)",
    )

    val effectiveAmount = if (isCustomSelected) customAmount.trim() else selectedAmount

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HarmonixColors.Card,
        modifier = modifier.navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header Icon
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF5252).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF5252),
                    modifier = Modifier.size(28.dp),
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Support Harmonix",
                color = HarmonixColors.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "Harmonix is 100% free, open-source, and contains zero ads or trackers. If you love using Harmonix, consider buying a coffee to fuel new features & updates!",
                color = HarmonixColors.Subtle,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )

            Spacer(Modifier.height(20.dp))

            // Amount Presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                presetAmounts.forEach { (amt, label) ->
                    val isChosen = !isCustomSelected && selectedAmount == amt
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.md))
                            .background(if (isChosen) HarmonixColors.Accent else HarmonixColors.CardBorder)
                            .clickable {
                                isCustomSelected = false
                                selectedAmount = amt
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (isChosen) HarmonixColors.White else HarmonixColors.Subtle,
                            fontSize = 13.sp,
                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }

                // Custom chip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppRadius.md))
                        .background(if (isCustomSelected) HarmonixColors.Accent else HarmonixColors.CardBorder)
                        .clickable { isCustomSelected = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "Custom Amount",
                        color = if (isCustomSelected) HarmonixColors.White else HarmonixColors.Subtle,
                        fontSize = 13.sp,
                        fontWeight = if (isCustomSelected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }

            if (isCustomSelected) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = customAmount,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() }) customAmount = input
                    },
                    label = { Text("Amount in INR (₹)") },
                    placeholder = { Text("e.g. 150") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HarmonixColors.Accent,
                        unfocusedBorderColor = HarmonixColors.CardBorder,
                        focusedTextColor = HarmonixColors.White,
                        unfocusedTextColor = HarmonixColors.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(20.dp))

            // Primary Pay Button (UPI Apps: GPay, PhonePe, Paytm, BHIM, Cred)
            Button(
                onClick = {
                    launchUpiPayment(
                        context = context,
                        amount = effectiveAmount,
                        targetPackage = null,
                        onFailure = { msg -> snackbar(msg) },
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(AppRadius.md),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HarmonixColors.Accent,
                    contentColor = HarmonixColors.White,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalCafe,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Pay ₹${if (effectiveAmount.isEmpty()) "50" else effectiveAmount} via UPI Apps",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
            }

            Spacer(Modifier.height(10.dp))

            // Direct App Shortcuts
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                QUICK_UPI_APPS.forEach { app ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.sm))
                            .background(HarmonixColors.Background)
                            .border(1.dp, HarmonixColors.CardBorder, RoundedCornerShape(AppRadius.sm))
                            .clickable {
                                launchUpiPayment(
                                    context = context,
                                    amount = effectiveAmount,
                                    targetPackage = app.packageName,
                                    onFailure = { msg -> snackbar(msg) },
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = app.name,
                            color = HarmonixColors.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Copy UPI ID row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.md))
                    .background(HarmonixColors.Background)
                    .border(1.dp, HarmonixColors.CardBorder, RoundedCornerShape(AppRadius.md))
                    .clickable {
                        copyToClipboard(context, DEFAULT_UPI_ID)
                        snackbar("Copied UPI ID ($DEFAULT_UPI_ID) to clipboard!")
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "UPI ID",
                        color = HarmonixColors.Subtle,
                        fontSize = 11.sp,
                    )
                    Text(
                        text = DEFAULT_UPI_ID,
                        color = HarmonixColors.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Copy",
                        color = HarmonixColors.Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy UPI ID",
                        tint = HarmonixColors.Accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Other ways to support
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TextButton(
                    onClick = {
                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(BUY_ME_A_COFFEE_URL))
                        context.startActivity(browserIntent)
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = HarmonixColors.Subtle,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Buy Me A Coffee",
                        color = HarmonixColors.Subtle,
                        fontSize = 12.sp,
                    )
                }

                TextButton(
                    onClick = {
                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_SPONSORS_URL))
                        context.startActivity(browserIntent)
                    },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = HarmonixColors.Subtle,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "GitHub Sponsors",
                        color = HarmonixColors.Subtle,
                        fontSize = 12.sp,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("UPI ID", text)
    clipboard.setPrimaryClip(clip)
}

private fun launchUpiPayment(
    context: Context,
    amount: String,
    targetPackage: String? = null,
    onFailure: (String) -> Unit,
) {
    val amtFloat = amount.toDoubleOrNull() ?: 50.0
    val formattedAmt = String.format(java.util.Locale.US, "%.2f", amtFloat)

    val uri = Uri.Builder()
        .scheme("upi")
        .authority("pay")
        .appendQueryParameter("pa", DEFAULT_UPI_ID)
        .appendQueryParameter("pn", DEFAULT_PAYEE_NAME)
        .appendQueryParameter("mc", "")
        .appendQueryParameter("tr", System.currentTimeMillis().toString())
        .appendQueryParameter("tn", "Support Harmonix Development")
        .appendQueryParameter("am", formattedAmt)
        .appendQueryParameter("cu", "INR")
        .build()

    val upiIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        if (!targetPackage.isNullOrBlank()) {
            setPackage(targetPackage)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    try {
        if (!targetPackage.isNullOrBlank()) {
            context.startActivity(upiIntent)
        } else {
            val chooser = Intent.createChooser(upiIntent, "Pay ₹$formattedAmt via UPI (GPay, PhonePe, Paytm, etc.)").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    } catch (e: Exception) {
        // Fallback: try raw intent without chooser if chooser threw
        if (targetPackage.isNullOrBlank()) {
            try {
                context.startActivity(upiIntent)
                return
            } catch (_: Exception) {}
        }
        copyToClipboard(context, DEFAULT_UPI_ID)
        onFailure("No compatible UPI app found. Copied UPI ID $DEFAULT_UPI_ID to clipboard!")
    }
}

