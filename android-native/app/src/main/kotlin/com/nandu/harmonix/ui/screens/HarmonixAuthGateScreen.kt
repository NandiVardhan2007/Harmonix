package com.nandu.harmonix.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nandu.harmonix.R
import com.nandu.harmonix.data.backend.AuthRepository
import com.nandu.harmonix.data.backend.BackendEntryPoint
import com.nandu.harmonix.data.backend.DeviceLoginRepository
import com.nandu.harmonix.data.backend.GoogleSignInHelper
import com.nandu.harmonix.ui.screens.settings.LegalDocType
import com.nandu.harmonix.ui.screens.settings.legalSectionsFor
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

@Composable
fun HarmonixAuthGateScreen(
  authRepository: AuthRepository,
  deviceLoginRepository: DeviceLoginRepository,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val supportRepository = remember(context) {
    EntryPointAccessors.fromApplication(context.applicationContext, BackendEntryPoint::class.java)
      .supportRepository()
  }

  var mode by remember { mutableStateOf("signin") } // signin | signup | signup_otp | reset_request | reset_confirm
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var otp by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  var agreedToTerms by remember { mutableStateOf(supportRepository.userAgreementAccepted.value) }
  var agreementError by remember { mutableStateOf(false) }
  val diagnosticsEnabled by supportRepository.diagnosticsSharing.collectAsState()
  var errorText by remember { mutableStateOf<String?>(null) }
  var infoText by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  var legalPreviewType by remember { mutableStateOf<LegalDocType?>(null) }

  fun switchMode(nextMode: String) {
    mode = nextMode
    errorText = null
    infoText = null
    password = ""
    confirmPassword = ""
    agreementError = false
  }

  val isOtpMode = mode == "signup_otp" || mode == "reset_confirm"
  val backTarget =
    when (mode) {
      "signup" -> "signin"
      "signup_otp" -> "signup"
      "reset_request" -> "signin"
      "reset_confirm" -> "reset_request"
      else -> null
    }

  Scaffold { padding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .systemBarsPadding()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 28.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        if (backTarget != null) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            TextButton(onClick = { switchMode(backTarget) }, enabled = !busy) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(6.dp))
              Text("Back")
            }
          }
        }

        // Concentric circular brand emblem
        Box(
          modifier =
            Modifier.size(104.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier.size(84.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Image(
              painter = painterResource(R.mipmap.ic_launcher_foreground),
              contentDescription = "Harmonix",
              modifier = Modifier.size(64.dp).clip(CircleShape),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text =
              when (mode) {
                "signup" -> "Create your Harmonix Account"
                "signup_otp" -> "Verify your Email"
                "reset_request" -> "Reset Password"
                "reset_confirm" -> "Set New Password"
                else -> "Welcome to Harmonix"
              },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          Text(
            text =
              when (mode) {
                "signup" -> "Sync playlists, friends, and live listening across devices"
                "signup_otp" -> "Enter the 6-digit verification code sent to $email"
                "reset_request" -> "We'll send a 6-digit recovery code to your email"
                "reset_confirm" -> "Enter your recovery code and choose a new password"
                else -> "Sign in to listen, sync your library, and manage linked devices"
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        // Outer concentric card: 32.dp with 18.dp padding -> inner cards/inputs use 16.dp / 14.dp
        ElevatedCard(shape = RoundedCornerShape(32.dp), modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (!isOtpMode) {
              OutlinedTextField(
                value = email,
                onValueChange = {
                  email = it
                  errorText = null
                },
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
              )
            }

            if (isOtpMode) {
              HeroUiOtpBlock(
                title = if (mode == "reset_confirm") "Reset password" else "Verify account",
                email = email,
                maskForReset = mode == "reset_confirm",
                otp = otp,
                onOtpChange = { next ->
                  otp = next
                  errorText = null
                },
                hasError = errorText != null && otp.length < 6,
                enabled = !busy,
                onResendClick = {
                  if (busy || email.isBlank()) return@HeroUiOtpBlock
                  busy = true
                  errorText = null
                  infoText = null
                  scope.launch {
                    runCatching {
                      if (mode == "signup_otp") {
                        authRepository.resendSignupOtp(email)
                      } else {
                        authRepository.requestPasswordReset(email)
                      }
                    }.onSuccess {
                      val displayTarget =
                        formatOtpTargetEmail(email, maskForReset = mode == "reset_confirm")
                      infoText = "A new 6-digit code was sent to $displayTarget."
                    }.onFailure { err ->
                      errorText = err.message ?: "Failed to resend code"
                    }
                    busy = false
                  }
                },
              )
            }

            if (mode == "signin" || mode == "signup" || mode == "reset_confirm") {
              OutlinedTextField(
                value = password,
                onValueChange = {
                  password = it
                  errorText = null
                },
                label = {
                  Text(if (mode == "reset_confirm") "New Password (min 6 chars)" else "Password")
                },
                singleLine = true,
                visualTransformation =
                  if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                  IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                      imageVector =
                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                      contentDescription = if (showPassword) "Hide password" else "Show password",
                    )
                  }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
              )
            }

            if (mode == "signup" || mode == "reset_confirm") {
              OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                  confirmPassword = it
                  errorText = null
                },
                label = {
                  Text(if (mode == "reset_confirm") "Confirm New Password" else "Confirm Password")
                },
                singleLine = true,
                visualTransformation =
                  if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
              )
            }

            if (mode == "signup") {
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border =
                  BorderStroke(
                    width = 1.dp,
                    color =
                      if (agreementError) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                      } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                      },
                  ),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy) {
                          val next = !agreedToTerms
                          agreedToTerms = next
                          agreementError = false
                          errorText = null
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Checkbox(
                      checked = agreedToTerms,
                      onCheckedChange = { checked ->
                        agreedToTerms = checked
                        agreementError = false
                        errorText = null
                      },
                      enabled = !busy,
                    )
                    Column(modifier = Modifier.padding(top = 10.dp, end = 6.dp)) {
                      Text(
                        text = "I accept the Harmonix User Agreement",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                      )
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text =
                          if (agreementError) {
                            "You must accept the user agreement to continue"
                          } else {
                            "Required to create an account and sync your library safely across devices."
                          },
                        style = MaterialTheme.typography.bodySmall,
                        color =
                          if (agreementError) {
                            MaterialTheme.colorScheme.error
                          } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                          },
                      )
                      Spacer(modifier = Modifier.height(6.dp))
                      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                          text = "Privacy Policy",
                          style = MaterialTheme.typography.labelMedium,
                          color = MaterialTheme.colorScheme.primary,
                          textDecoration = TextDecoration.Underline,
                          modifier = Modifier.clickable { legalPreviewType = LegalDocType.PRIVACY_POLICY },
                        )
                        Text(
                          text = "Terms & Conditions",
                          style = MaterialTheme.typography.labelMedium,
                          color = MaterialTheme.colorScheme.primary,
                          textDecoration = TextDecoration.Underline,
                          modifier = Modifier.clickable {
                            legalPreviewType = LegalDocType.TERMS_AND_CONDITIONS
                          },
                        )
                      }
                    }
                  }

                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !busy) {
                          scope.launch { supportRepository.setDiagnosticsSharingEnabled(!diagnosticsEnabled) }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Checkbox(
                      checked = diagnosticsEnabled,
                      onCheckedChange = { checked ->
                        scope.launch { supportRepository.setDiagnosticsSharingEnabled(checked) }
                      },
                      enabled = !busy,
                    )
                    Column(modifier = Modifier.padding(top = 10.dp, end = 6.dp)) {
                      Text(
                        text = "Share crash logs & diagnostics for improvements",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                      )
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text =
                          "Helps fix playback crashes and improve app stability. No passwords or personal library data are collected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }

            if (mode == "signin") {
              TextButton(
                onClick = { switchMode("reset_request") },
                modifier = Modifier.align(Alignment.End),
              ) {
                Text("Forgot password?")
              }
            }

            errorText?.let {
              Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
              )
            }

            infoText?.let {
              Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
              )
            }

            Button(
              onClick = {
                if ((mode == "signup" || mode == "reset_confirm") && password != confirmPassword) {
                  errorText = "Passwords do not match"
                  return@Button
                }
                if (mode == "signup" && !agreedToTerms) {
                  agreementError = true
                  errorText = "You must accept the User Agreement to create an account"
                  return@Button
                }
                busy = true
                errorText = null
                infoText = null
                scope.launch {
                  runCatching {
                    when (mode) {
                      "signup" -> {
                        supportRepository.setUserAgreementAccepted(true)
                        authRepository.signUp(email, password)
                        otp = ""
                        mode = "signup_otp"
                        infoText = "Verification code sent! Check your inbox and spam folder."
                      }
                      "signup_otp" -> {
                        authRepository.confirmSignupOtp(email, otp)
                        runCatching { deviceLoginRepository.registerSession() }
                      }
                      "reset_request" -> {
                        authRepository.requestPasswordReset(email)
                        password = ""
                        confirmPassword = ""
                        otp = ""
                        mode = "reset_confirm"
                        infoText = "Recovery code sent! Check your inbox and spam folder."
                      }
                      "reset_confirm" -> {
                        authRepository.confirmPasswordReset(email, otp, password)
                        password = ""
                        confirmPassword = ""
                        otp = ""
                        mode = "signin"
                        infoText = "Password updated. Sign in with your new password."
                      }
                      else -> {
                        authRepository.signInWithPassword(email, password)
                        runCatching { deviceLoginRepository.registerSession() }
                      }
                    }
                  }.onFailure { err ->
                    errorText = err.message ?: "Authentication failed"
                  }
                  busy = false
                }
              },
              enabled =
                !busy &&
                  email.isNotBlank() &&
                  when (mode) {
                    "signup" -> password.length >= 6 && confirmPassword == password
                    "signup_otp" -> otp.length == 6
                    "reset_request" -> true
                    "reset_confirm" -> otp.length == 6 && password.length >= 6 && confirmPassword == password
                    else -> password.isNotBlank()
                  },
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
              if (busy) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              } else {
                Text(
                  text =
                    when (mode) {
                      "signup" -> "Create Account"
                      "signup_otp" -> "Verify Email"
                      "reset_request" -> "Send Recovery Code"
                      "reset_confirm" -> "Update Password"
                      else -> "Sign In"
                    },
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }

            if (mode == "reset_request") {
              TextButton(
                onClick = { switchMode("reset_confirm") },
                modifier = Modifier.align(Alignment.CenterHorizontally),
              ) {
                Text("Already have a recovery code? Enter code")
              }
            }

            if (mode == "signin" || mode == "signup") {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                HorizontalDivider(modifier = Modifier.weight(1f))
                Text(
                  "OR",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(modifier = Modifier.weight(1f))
              }

              OutlinedButton(
                onClick = {
                  busy = true
                  errorText = null
                  infoText = null
                  scope.launch {
                    runCatching {
                      val idToken = GoogleSignInHelper.requestIdToken(context)
                      authRepository.signInWithGoogleIdToken(idToken)
                      runCatching { deviceLoginRepository.registerSession() }
                    }.onFailure { err ->
                      val msg = err.message ?: "Google sign-in unavailable"
                      errorText = msg
                      Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                    busy = false
                  }
                },
                enabled = !busy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(26.dp)
                      .clip(CircleShape)
                      .background(Color.White),
                  contentAlignment = Alignment.Center,
                ) {
                  Image(
                    painter = painterResource(R.drawable.ic_google),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Spacer(modifier = Modifier.size(10.dp))
                Text("Continue with Google", fontWeight = FontWeight.Medium)
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
            ) {
              if (mode == "signin") {
                TextButton(onClick = { switchMode("signup") }) {
                  Text("New to Harmonix? Sign Up")
                }
              } else {
                TextButton(onClick = { switchMode("signin") }) {
                  Text("Already have an account? Sign In")
                }
              }
            }
          }
        }
      }
    }
  }

  legalPreviewType?.let { docType ->
    val sections = remember(docType) { legalSectionsFor(docType) }
    AlertDialog(
      onDismissRequest = { legalPreviewType = null },
      title = { Text(docType.title, fontWeight = FontWeight.SemiBold) },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = docType.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          sections.forEach { sec ->
            Text(
              text = sec.heading,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = sec.body,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { legalPreviewType = null }) { Text("Close") }
      },
    )
  }
}

private fun formatOtpTargetEmail(raw: String, maskForReset: Boolean): String {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return "your email"
  if (!maskForReset) return trimmed
  val atIdx = trimmed.indexOf('@')
  if (atIdx <= 0) return trimmed
  val local = trimmed.substring(0, atIdx)
  val domainPart = trimmed.substring(atIdx) // includes '@' + domain
  return if (local.length > 4) {
    "****${local.takeLast(4)}$domainPart"
  } else {
    "$local$domainPart"
  }
}

@Composable
private fun HeroUiOtpBlock(
  title: String,
  email: String,
  maskForReset: Boolean,
  otp: String,
  onOtpChange: (String) -> Unit,
  hasError: Boolean,
  enabled: Boolean,
  onResendClick: () -> Unit,
) {
  val focusRequester = remember { FocusRequester() }
  var isFocused by remember { mutableStateOf(false) }
  val pulseTransition = rememberInfiniteTransition(label = "otp_caret")
  val caretAlpha by
    pulseTransition.animateFloat(
      initialValue = 1f,
      targetValue = 0f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 550),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "otp_caret_alpha",
    )

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = Color(0xFF0A0A0C),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
    ) {
      Text(
        text = title,
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "We've sent a code to ${formatOtpTargetEmail(email, maskForReset)}",
        color = Color(0xFFA1A1AA),
        fontSize = 13.5.sp,
      )

      Spacer(modifier = Modifier.height(16.dp))

      BasicTextField(
        value = otp,
        onValueChange = { next ->
          onOtpChange(next.filter { it.isDigit() }.take(6))
        },
        enabled = enabled,
        singleLine = true,
        keyboardOptions =
          KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        cursorBrush = SolidColor(Color.Transparent),
        modifier =
          Modifier.fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(enabled = enabled) { focusRequester.requestFocus() },
        decorationBox = {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            repeat(6) { index ->
              if (index == 3) {
                Box(
                  modifier =
                    Modifier.padding(horizontal = 2.dp)
                      .width(7.dp)
                      .height(2.dp)
                      .clip(RoundedCornerShape(1.dp))
                      .background(Color(0xFF52525B)),
                )
              }
              val digit = otp.getOrNull(index)?.toString() ?: ""
              val isActiveSlot = isFocused && index == otp.length.coerceAtMost(5)
              Box(
                modifier =
                  Modifier.weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                      if (isActiveSlot || digit.isNotEmpty()) {
                        Color(0xFF2B2B30)
                      } else {
                        Color(0xFF232327)
                      },
                    )
                    .then(
                      when {
                        hasError ->
                          Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.error,
                            RoundedCornerShape(12.dp),
                          )
                        isActiveSlot ->
                          Modifier.border(
                            1.5.dp,
                            Color.White.copy(alpha = 0.55f),
                            RoundedCornerShape(12.dp),
                          )
                        else -> Modifier
                      },
                    ),
                contentAlignment = Alignment.Center,
              ) {
                if (digit.isNotEmpty()) {
                  Text(
                    text = digit,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                  )
                } else if (isActiveSlot && enabled) {
                  Box(
                    modifier =
                      Modifier.width(2.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(Color.White.copy(alpha = caretAlpha)),
                  )
                }
              }
            }
          }
        },
      )

      Spacer(modifier = Modifier.height(14.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Didn't receive a code?",
          color = Color(0xFFA1A1AA),
          fontSize = 13.5.sp,
        )
        Text(
          text = "Resend",
          color = if (enabled) Color.White else Color(0xFF71717A),
          fontSize = 13.5.sp,
          fontWeight = FontWeight.Medium,
          textDecoration = TextDecoration.Underline,
          modifier = Modifier.clickable(enabled = enabled, onClick = onResendClick),
        )
      }
    }
  }
}
