package com.nandu.harmonix.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.LocalPlayerAwareWindowInsets
import com.nandu.harmonix.R
import com.nandu.harmonix.data.backend.BackendEntryPoint
import com.nandu.harmonix.ui.component.IconButton
import com.nandu.harmonix.ui.utils.backToMain
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SendFeedbackScreen(
  navController: NavController,
  scrollBehavior: TopAppBarScrollBehavior,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val supportRepo = remember {
    EntryPointAccessors.fromApplication(
        context.applicationContext,
        BackendEntryPoint::class.java,
      )
      .supportRepository()
  }

  val categories = listOf("Feature Request", "UI & Design", "Audio & DSP", "General")
  var selectedCategory by remember { mutableStateOf("Feature Request") }
  var rating by remember { mutableIntStateOf(5) }
  var message by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var submitted by remember { mutableStateOf(false) }

  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      TopAppBar(
        title = { Text("Send Feedback") },
        navigationIcon = {
          IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
            Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
          }
        },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { padding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .windowInsetsPadding(
            LocalPlayerAwareWindowInsets.current.only(
              WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
            ),
          )
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      ElevatedCard(
        shape = RoundedCornerShape(28.dp),
        colors =
          CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Help shape Harmonix",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              "Tell us what you love or what we should improve next. Every message goes directly to the Harmonix team.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      ElevatedCard(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "How's your experience?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            for (star in 1..5) {
              M3IconButton(onClick = { rating = star }) {
                Icon(
                  painter = painterResource(R.drawable.star),
                  contentDescription = "$star stars",
                  tint =
                    if (star <= rating) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                  modifier = Modifier.size(32.dp),
                )
              }
            }
          }

          Text(
            text = "Topic",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            categories.forEach { cat ->
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat) },
              )
            }
          }
        }
      }

      ElevatedCard(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = message,
            onValueChange = { if (it.length <= 3500) message = it },
            label = { Text("Your feedback") },
            placeholder = { Text("Describe your idea or suggestion...") },
            minLines = 5,
            maxLines = 10,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            text = "${message.length} / 3500",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.End),
          )
          OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Reply email (optional)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      if (submitted) {
        ElevatedCard(
          shape = RoundedCornerShape(20.dp),
          colors =
            CardDefaults.elevatedCardColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(painterResource(R.drawable.check), contentDescription = null)
            Text(
              "Thanks! Your feedback was sent.",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      Button(
        onClick = {
          busy = true
          submitted = false
          val formatted =
            buildString {
                appendLine("[Feedback] Category: $selectedCategory | Rating: $rating/5")
                appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                if (email.isNotBlank()) appendLine("Reply-To: ${email.trim()}")
                appendLine()
                append(message.trim())
              }
              .take(4000)
          scope.launch {
            runCatching { supportRepo.submitFeedback(formatted) }
              .onSuccess {
                submitted = true
                message = ""
                Toast.makeText(context, "Feedback sent!", Toast.LENGTH_SHORT).show()
              }
              .onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Failed to send feedback",
                    Toast.LENGTH_LONG,
                  )
                  .show()
              }
            busy = false
          }
        },
        enabled = !busy && message.isNotBlank(),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().height(54.dp),
      ) {
        if (busy) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Icon(
            painterResource(R.drawable.send_chat),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text("Submit Feedback", fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(Modifier.height(80.dp))
    }
  }
}
