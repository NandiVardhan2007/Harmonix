package com.nandu.harmonix.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nandu.harmonix.R
import com.nandu.harmonix.data.backend.AuthRepository
import com.nandu.harmonix.data.backend.DeviceLoginRepository
import com.nandu.harmonix.data.backend.GoogleSignInHelper
import kotlinx.coroutines.launch

@Composable
fun HarmonixAuthGateScreen(
  authRepository: AuthRepository,
  deviceLoginRepository: DeviceLoginRepository,
) {
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current
  val scope = rememberCoroutineScope()

  var mode by remember { mutableStateOf("signin") } // signin | signup | signup_otp | reset_request | reset_confirm
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var otp by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }
  var infoText by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }

  Scaffold { padding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .systemBarsPadding()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 32.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        Image(
          painter = painterResource(R.mipmap.ic_launcher_foreground),
          contentDescription = "Harmonix",
          modifier = Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)),
        )

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text =
              when (mode) {
                "signup" -> "Create your Harmonix Account"
                "signup_otp" -> "Verify your Email"
                "reset_request", "reset_confirm" -> "Reset Password"
                else -> "Welcome to Harmonix"
              },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          Text(
            text =
              when (mode) {
                "signup_otp" -> "Enter the 6-digit code sent to $email"
                "reset_request" -> "We'll send a 6-digit recovery code to your email"
                "reset_confirm" -> "Enter the recovery code and choose a new password"
                else -> "Sign in to listen, sync your library, and manage linked devices"
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        ElevatedCard(shape = RoundedCornerShape(32.dp), modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            OutlinedTextField(
              value = email,
              onValueChange = { email = it },
              label = { Text("Email") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth(),
            )

            if (mode == "signin" || mode == "signup" || mode == "reset_confirm") {
              OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = {
                  Text(if (mode == "reset_confirm") "New Password (min 6 chars)" else "Password")
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
              )
            }

            if (mode == "signup_otp" || mode == "reset_confirm") {
              OutlinedTextField(
                value = otp,
                onValueChange = { otp = it },
                label = { Text("6-digit Email Code") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
              )
            }

            if (mode == "signin") {
              TextButton(
                onClick = {
                  errorText = null
                  infoText = null
                  mode = "reset_request"
                },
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
                busy = true
                errorText = null
                infoText = null
                scope.launch {
                  runCatching {
                    when (mode) {
                      "signup" -> {
                        authRepository.signUp(email, password)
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
                        otp = ""
                        mode = "reset_confirm"
                        infoText = "Recovery code sent! Check your inbox and spam folder."
                      }
                      "reset_confirm" -> {
                        authRepository.confirmPasswordReset(email, otp, password)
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
                    "signup" -> password.length >= 6
                    "signup_otp" -> otp.isNotBlank()
                    "reset_request" -> true
                    "reset_confirm" -> otp.isNotBlank() && password.length >= 6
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

            if (mode == "signup_otp" || mode == "reset_confirm") {
              TextButton(
                onClick = {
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
                      infoText = "A new 6-digit code was sent to $email."
                    }.onFailure { err ->
                      errorText = err.message ?: "Failed to resend code"
                    }
                    busy = false
                  }
                },
                enabled = !busy && email.isNotBlank(),
                modifier = Modifier.align(Alignment.End),
              ) {
                Text("Resend Code")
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
                modifier = Modifier.fillMaxWidth().height(50.dp),
              ) {
                Text("Continue with Google", fontWeight = FontWeight.Medium)
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
            ) {
              if (mode == "signin") {
                TextButton(
                  onClick = {
                    errorText = null
                    infoText = null
                    mode = "signup"
                  },
                ) {
                  Text("New to Harmonix? Sign Up")
                }
              } else {
                TextButton(
                  onClick = {
                    errorText = null
                    infoText = null
                    mode = "signin"
                  },
                ) {
                  Text("Already have an account? Sign In")
                }
              }
            }
          }
        }
      }
    }
  }
}
