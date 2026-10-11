package com.nandu.harmonix.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.R
import com.nandu.harmonix.ui.components.PressableScale
import com.nandu.harmonix.ui.theme.AppRadius
import com.nandu.harmonix.ui.theme.AppSpacing
import com.nandu.harmonix.ui.theme.HarmonixColors

/**
 * Sign-in / sign-up gate. Shown by [com.nandu.harmonix.ui.HarmonixRoot] whenever no user is
 * signed in, so the app is reachable only after authentication (required-sign-in per the
 * product brief). Offers Google sign-in and email/password (with registration + password
 * reset), matching the app's pure-black, monochrome, red-accent language.
 */
@Composable
fun AuthScreen(
    vm: AuthViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // Passwords are kept in plain `remember`, never `rememberSaveable`: saveable state is
    // written to the instance-state Bundle (persisted to disk, captured in bug reports /
    // auto-backup), so credentials must not live there. A rotation clearing the password
    // field is an acceptable trade for not persisting it.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    val isSignUp = ui.mode == AuthMode.SIGN_UP

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonixColors.Background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = AppSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(56.dp))

        // ---- Brand mark + wordmark ----------------------------------------------------
        Image(
            painter = painterResource(R.drawable.ic_harmonix_symbol),
            contentDescription = null,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(AppSpacing.md))
        Text(
            "Harmonix",
            color = HarmonixColors.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1).sp,
        )
        Spacer(Modifier.height(AppSpacing.xs))
        AnimatedContent(
            targetState = isSignUp,
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
            label = "subtitle",
        ) { signUp ->
            Text(
                if (signUp) "Create your account to sync your music" else "Sign in to pick up where you left off",
                color = HarmonixColors.Subtle,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(32.dp))

        // ---- Name (sign-up only) ------------------------------------------------------
        AnimatedVisibility(
            visible = isSignUp,
            enter = fadeIn(tween(240)) + expandVertically(tween(240)),
            exit = fadeOut(tween(160)) + shrinkVertically(tween(160)),
        ) {
            Column {
                AuthField(
                    value = name,
                    onChange = { name = it; vm.clearMessages() },
                    label = "Name",
                    leading = Icons.Outlined.Person,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                )
                Spacer(Modifier.height(AppSpacing.sm))
            }
        }

        // ---- Email --------------------------------------------------------------------
        AuthField(
            value = email,
            onChange = { email = it; vm.clearMessages() },
            label = "Email",
            leading = Icons.Outlined.Email,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Next,
        )
        Spacer(Modifier.height(AppSpacing.sm))

        // ---- Password -----------------------------------------------------------------
        AuthField(
            value = password,
            onChange = { password = it; vm.clearMessages() },
            label = "Password",
            leading = Icons.Outlined.Lock,
            keyboardType = KeyboardType.Password,
            imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done,
            visual = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailing = {
                Icon(
                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (showPassword) "Hide password" else "Show password",
                    tint = HarmonixColors.Subtle,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { showPassword = !showPassword },
                )
            },
        )

        // ---- Confirm (sign-up only) ---------------------------------------------------
        AnimatedVisibility(
            visible = isSignUp,
            enter = fadeIn(tween(240)) + expandVertically(tween(240)),
            exit = fadeOut(tween(160)) + shrinkVertically(tween(160)),
        ) {
            Column {
                Spacer(Modifier.height(AppSpacing.sm))
                AuthField(
                    value = confirm,
                    onChange = { confirm = it; vm.clearMessages() },
                    label = "Confirm password",
                    leading = Icons.Outlined.Lock,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    visual = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                )
            }
        }

        // ---- Forgot password (sign-in only) -------------------------------------------
        AnimatedVisibility(visible = !isSignUp) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Text(
                    "Forgot password?",
                    color = HarmonixColors.Subtle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .padding(top = AppSpacing.xs)
                        .clip(RoundedCornerShape(AppRadius.sm))
                        .clickable(enabled = !ui.busy) { vm.sendPasswordReset(email) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                )
            }
        }

        // ---- Error / info banner ------------------------------------------------------
        AnimatedVisibility(visible = ui.error != null || ui.info != null) {
            val isError = ui.error != null
            Text(
                text = ui.error ?: ui.info.orEmpty(),
                color = if (isError) HarmonixColors.AccentBright else HarmonixColors.Emerald,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.md),
            )
        }

        Spacer(Modifier.height(AppSpacing.lg))

        // ---- Primary CTA --------------------------------------------------------------
        PrimaryButton(
            label = if (isSignUp) "Create account" else "Sign in",
            busy = ui.busy,
            onClick = {
                if (isSignUp) vm.register(name, email, password, confirm)
                else vm.signInWithEmail(email, password)
            },
        )

        Spacer(Modifier.height(AppSpacing.md))

        // ---- Divider ------------------------------------------------------------------
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f).height(1.dp).background(HarmonixColors.Border))
            Text("  or  ", color = HarmonixColors.Faint, fontSize = 12.sp)
            Box(Modifier.weight(1f).height(1.dp).background(HarmonixColors.Border))
        }

        Spacer(Modifier.height(AppSpacing.md))

        // ---- Google sign-in -----------------------------------------------------------
        GoogleButton(enabled = !ui.busy, onClick = { vm.signInWithGoogle(context) })

        Spacer(Modifier.height(AppSpacing.xl))

        // ---- Mode toggle --------------------------------------------------------------
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (isSignUp) "Already have an account?" else "New to Harmonix?",
                color = HarmonixColors.Subtle,
                fontSize = 14.sp,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (isSignUp) "Sign in" else "Create one",
                color = HarmonixColors.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(AppRadius.sm))
                    .clickable(enabled = !ui.busy) {
                        vm.switchMode(if (isSignUp) AuthMode.SIGN_IN else AuthMode.SIGN_UP)
                    }
                    .padding(vertical = 4.dp, horizontal = 4.dp),
            )
        }

        Spacer(Modifier.height(AppSpacing.xl))
    }
}

@Composable
private fun AuthField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    leading: androidx.compose.ui.graphics.vector.ImageVector,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    visual: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        leadingIcon = { Icon(leading, null, tint = HarmonixColors.Subtle, modifier = Modifier.size(20.dp)) },
        trailingIcon = trailing,
        visualTransformation = visual,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(),
        shape = RoundedCornerShape(AppRadius.md),
        modifier = Modifier.fillMaxWidth(),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = HarmonixColors.SurfaceHi,
            unfocusedContainerColor = HarmonixColors.SurfaceHi,
            disabledContainerColor = HarmonixColors.SurfaceHi,
            focusedIndicatorColor = HarmonixColors.Accent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = HarmonixColors.Accent,
            focusedLabelColor = HarmonixColors.Accent,
            unfocusedLabelColor = HarmonixColors.Faint,
            focusedTextColor = HarmonixColors.White,
            unfocusedTextColor = HarmonixColors.White,
        ),
    )
}

@Composable
private fun PrimaryButton(label: String, busy: Boolean, onClick: () -> Unit) {
    PressableScale(onTap = { if (!busy) onClick() }, enabled = !busy, pressedScale = 0.97f) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(AppRadius.full))
                .background(HarmonixColors.Accent),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GoogleButton(enabled: Boolean, onClick: () -> Unit) {
    PressableScale(onTap = { if (enabled) onClick() }, enabled = enabled, pressedScale = 0.97f) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(AppRadius.full))
                .background(HarmonixColors.SurfaceHi)
                .padding(horizontal = AppSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_google),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(AppSpacing.sm))
            Text("Continue with Google", color = HarmonixColors.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
