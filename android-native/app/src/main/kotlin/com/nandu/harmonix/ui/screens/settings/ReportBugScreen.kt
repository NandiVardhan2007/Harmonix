package com.nandu.harmonix.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.nandu.harmonix.BuildConfig
import com.nandu.harmonix.LocalPlayerAwareWindowInsets
import com.nandu.harmonix.R
import com.nandu.harmonix.data.backend.BackendEntryPoint
import com.nandu.harmonix.ui.component.IconButton
import com.nandu.harmonix.ui.utils.backToMain
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

private data class BugAttachment(
  val uri: Uri,
  val name: String,
  val mimeType: String,
  val sizeBytes: Long,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportBugScreen(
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

  val categories =
    listOf("Playback", "Crash / Freeze", "Downloads", "Audio / EQ / DAC", "Account / Sync", "Other")
  var selectedCategory by remember { mutableStateOf("Playback") }
  var title by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  val attachments = remember { mutableStateListOf<BugAttachment>() }
  var busy by remember { mutableStateOf(false) }
  var submitted by remember { mutableStateOf(false) }

  val mediaPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
      uris.forEach { uri ->
        if (attachments.any { it.uri == uri }) return@forEach
        val mime = context.contentResolver.getType(uri).orEmpty()
        var name = uri.lastPathSegment ?: "attachment"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (cursor.moveToFirst()) {
            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
            if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
          }
        }
        attachments.add(BugAttachment(uri = uri, name = name, mimeType = mime, sizeBytes = size))
      }
    }

  fun buildReportText(): String =
    buildString {
        appendLine("[Bug Report] Category: $selectedCategory")
        appendLine("Summary: ${title.trim()}")
        appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
        if (attachments.isNotEmpty()) {
          appendLine("Attachments (${attachments.size}):")
          attachments.forEach { att ->
            val kb = (att.sizeBytes / 1024L).coerceAtLeast(1L)
            appendLine(" - ${att.name} (${att.mimeType.ifBlank { "media" }}, ${kb} KB)")
          }
        }
        appendLine()
        append(description.trim())
      }
      .take(9800)

  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      TopAppBar(
        title = { Text("Report Bug or Issue") },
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
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
          ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            painterResource(R.drawable.bug_report),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(28.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Report a Bug or Issue",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text =
                "Explain what went wrong and attach screenshots or screen recordings so we can fix it fast.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      ElevatedCard(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "Issue Area",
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

          OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= 120) title = it },
            label = { Text("Short issue summary") },
            placeholder = { Text("e.g. Playback stops when locking screen") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = description,
            onValueChange = { if (it.length <= 8000) description = it },
            label = { Text("Explain the issue & steps to reproduce") },
            placeholder = { Text("1. Open...\n2. Tap...\n3. What happened vs expected...") },
            minLines = 5,
            maxLines = 12,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Contact email (optional)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      ElevatedCard(shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "Screenshots & Screen Recordings",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Attach images or videos showing the bug.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          OutlinedButton(
            onClick = { mediaPicker.launch(arrayOf("image/*", "video/*")) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(
              painterResource(R.drawable.image),
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("Attach Pictures or Screen Recording")
          }

          attachments.forEach { att ->
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                if (att.mimeType.startsWith("image/")) {
                  AsyncImage(
                    model = att.uri,
                    contentDescription = att.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)),
                  )
                } else {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(
                      painterResource(R.drawable.slow_motion_video),
                      contentDescription = "Video",
                      modifier = Modifier.padding(12.dp),
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = att.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val kb = (att.sizeBytes / 1024L).coerceAtLeast(1L)
                  Text(
                    text = "${if (att.mimeType.startsWith("video/")) "Screen recording" else "Image"} · ${kb} KB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                M3IconButton(onClick = { attachments.remove(att) }) {
                  Icon(painterResource(R.drawable.close), contentDescription = "Remove")
                }
              }
            }
          }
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
              "Bug report submitted! Thank you for helping improve Harmonix.",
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
          val reportBody = buildReportText()
          scope.launch {
            runCatching {
                supportRepo.submitContact(
                  name = "${Build.MANUFACTURER} ${Build.MODEL}",
                  email = email.trim(),
                  message = reportBody,
                )
              }
              .onSuccess {
                submitted = true
                Toast.makeText(context, "Bug report submitted!", Toast.LENGTH_SHORT).show()
              }
              .onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Failed to submit bug report",
                    Toast.LENGTH_LONG,
                  )
                  .show()
              }
            busy = false
          }
        },
        enabled = !busy && title.isNotBlank() && description.isNotBlank(),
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
            painterResource(R.drawable.bug_report),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text("Submit Bug Report", fontWeight = FontWeight.SemiBold)
        }
      }

      if (attachments.isNotEmpty()) {
        OutlinedButton(
          onClick = {
            val uris = ArrayList(attachments.map { it.uri })
            val emailIntent =
              Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_EMAIL, arrayOf("harmonixapplication@gmail.com"))
                putExtra(Intent.EXTRA_SUBJECT, "Harmonix Bug Report: ${title.trim()}")
                putExtra(Intent.EXTRA_TEXT, buildReportText())
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
              }
            runCatching {
                context.startActivity(
                  Intent.createChooser(emailIntent, "Send media attachments via Email"),
                )
              }
              .onFailure {
                Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
              }
          },
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Text("Also Send Media Files via Email App")
        }
      }

      Spacer(Modifier.height(80.dp))
    }
  }
}
