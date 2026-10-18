package com.nandu.harmonix.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nandu.harmonix.data.ai.AiRepository
import com.nandu.harmonix.ui.components.LocalSnackbar
import com.nandu.harmonix.ui.settings.SettingsViewModel
import com.nandu.harmonix.ui.theme.HarmonixColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(
    onBack: () -> Unit,
    settingsVm: SettingsViewModel = hiltViewModel(),
    aiRepo: AiRepository = hiltViewModel<AiViewModel>().aiRepo,
) {
    val settings by settingsVm.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val currentProvider = settings.aiProvider

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "AI Features & Providers",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        containerColor = Color.Black,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            // Hero card explaining BYOK
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(HarmonixColors.Surface)
                    .border(1.dp, HarmonixColors.Accent.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(HarmonixColors.Accent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = HarmonixColors.Accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Bring Your Own Key (BYOK)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Power natural-language AI Playlist Generation and Song Insights using your own keys. Your keys stay 100% on your device.",
                            color = HarmonixColors.Gray70,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Text(
                "SELECT AI PROVIDER",
                color = HarmonixColors.Gray70,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(10.dp))

            // Providers
            val providers = listOf(
                "groq" to "⚡ Groq (Recommended)",
                "openrouter" to "🌐 OpenRouter",
                "nvidia" to "🚀 NVIDIA NIM",
                "custom" to "🛠️ Custom / Local",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                providers.forEach { (id, label) ->
                    val isSelected = currentProvider == id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isSelected) HarmonixColors.Accent.copy(alpha = 0.25f) else HarmonixColors.Surface)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) HarmonixColors.Accent else Color.Transparent,
                                shape = RoundedCornerShape(20.dp),
                            )
                            .clickable {
                                testResult = null
                                settingsVm.setAiProvider(id)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            label,
                            color = if (isSelected) HarmonixColors.Accent else Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // Provider Configuration Section
            when (currentProvider) {
                "groq" -> {
                    Text("Groq API Key", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.groqKey,
                        onValueChange = {
                            settingsVm.setGroqKey(it)
                            settingsVm.setAiProvider("groq")
                        },
                        placeholder = { Text("gsk_...", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Key, null, tint = HarmonixColors.Accent) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Model Name", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.groqModel,
                        onValueChange = { settingsVm.setGroqModel(it) },
                        placeholder = { Text("openai/gpt-oss-20b", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = HarmonixColors.Gray70) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(8.dp))
                    // Preset chips for Groq
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b", "allam-2-7b").forEach { m ->
                            val isChosen = settings.groqModel == m || (settings.groqModel.isBlank() && m == "openai/gpt-oss-20b")
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isChosen) HarmonixColors.Accent.copy(alpha = 0.25f) else HarmonixColors.Surface)
                                    .border(1.dp, if (isChosen) HarmonixColors.Accent else HarmonixColors.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clickable { settingsVm.setGroqModel(m) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(m.substringAfter("/"), color = if (isChosen) HarmonixColors.Accent else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Default: openai/gpt-oss-20b. Sub-second response times. Keys available at console.groq.com",
                        color = HarmonixColors.Gray70,
                        fontSize = 11.sp,
                    )
                }

                "openrouter" -> {
                    Text("OpenRouter API Key", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.openRouterKey,
                        onValueChange = {
                            settingsVm.setOpenRouterKey(it)
                            settingsVm.setAiProvider("openrouter")
                        },
                        placeholder = { Text("sk-or-v1-...", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Key, null, tint = HarmonixColors.Accent) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Model Name", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.openRouterModel,
                        onValueChange = { settingsVm.setOpenRouterModel(it) },
                        placeholder = { Text("nvidia/nemotron-3.5-lightning:free", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = HarmonixColors.Gray70) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(8.dp))
                    // Preset chips for OpenRouter
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "nvidia/nemotron-3.5-lightning:free",
                            "liquid/lfm-2.5-2.6b:free",
                            "google/gemma-4-31b-it:free",
                            "meta-llama/llama-3.3-70b-instruct",
                            "deepseek/deepseek-chat",
                        ).forEach { m ->
                            val isChosen = settings.openRouterModel == m || (settings.openRouterModel.isBlank() && m.startsWith("nvidia/nemotron-3.5-lightning"))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isChosen) HarmonixColors.Accent.copy(alpha = 0.25f) else HarmonixColors.Surface)
                                    .border(1.dp, if (isChosen) HarmonixColors.Accent else HarmonixColors.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clickable { settingsVm.setOpenRouterModel(m) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(m.substringAfter("/").removeSuffix(":free"), color = if (isChosen) HarmonixColors.Accent else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Unified access to 200+ top LLMs. Keys available at openrouter.ai/keys",
                        color = HarmonixColors.Gray70,
                        fontSize = 11.sp,
                    )
                }

                "nvidia" -> {
                    Text("NVIDIA NIM API Key", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.nimKey,
                        onValueChange = {
                            settingsVm.setNimKey(it)
                            settingsVm.setAiProvider("nvidia")
                        },
                        placeholder = { Text("nvapi-...", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Key, null, tint = HarmonixColors.Accent) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Model Name", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.nimModel,
                        onValueChange = { settingsVm.setNimModel(it) },
                        placeholder = { Text("meta/llama-3.2-11b-vision-instruct", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = HarmonixColors.Gray70) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(8.dp))
                    // Preset chips for NVIDIA
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "meta/llama-3.2-11b-vision-instruct",
                            "nvidia/llama-3.1-nemotron-70b-instruct",
                            "deepseek-ai/deepseek-v4.1-flash",
                            "mistralai/mistral-7b-instruct-v0.3",
                            "openai/gpt-oss-20b",
                        ).forEach { m ->
                            val isChosen = settings.nimModel == m || (settings.nimModel.isBlank() && m.startsWith("meta/llama-3.2"))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isChosen) HarmonixColors.Accent.copy(alpha = 0.25f) else HarmonixColors.Surface)
                                    .border(1.dp, if (isChosen) HarmonixColors.Accent else HarmonixColors.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                    .clickable { settingsVm.setNimModel(m) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(m.substringAfter("/"), color = if (isChosen) HarmonixColors.Accent else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Enterprise-grade inference. Active models: Llama 3.2 11B Vision, Nemotron 70B, DeepSeek v4.1.",
                        color = HarmonixColors.Gray70,
                        fontSize = 11.sp,
                    )
                }

                "custom" -> {
                    Text("Base URL", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.customAiEndpoint,
                        onValueChange = {
                            settingsVm.setCustomAiEndpoint(it)
                            settingsVm.setAiProvider("custom")
                        },
                        placeholder = { Text("http://192.168.1.5:11434/v1", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Language, null, tint = HarmonixColors.Accent) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("API Key (Optional)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.customAiKey,
                        onValueChange = {
                            settingsVm.setCustomAiKey(it)
                            settingsVm.setAiProvider("custom")
                        },
                        placeholder = { Text("Optional authorization token", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Key, null, tint = HarmonixColors.Gray70) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Model Name", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = settings.customAiModel,
                        onValueChange = { settingsVm.setCustomAiModel(it) },
                        placeholder = { Text("llama3.2 or custom model identifier", color = HarmonixColors.Gray70) },
                        leadingIcon = { Icon(Icons.Rounded.Speed, null, tint = HarmonixColors.Gray70) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = aiTextFieldColors(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Compatible with any OpenAI-compatible server (Ollama, vLLM, LocalAI, LM Studio).",
                        color = HarmonixColors.Gray70,
                        fontSize = 11.sp,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // Test Connection Button
            Button(
                onClick = {
                    isTesting = true
                    testResult = null
                    scope.launch {
                        val key = when (currentProvider) {
                            "groq" -> settings.groqKey
                            "openrouter" -> settings.openRouterKey
                            "nvidia" -> settings.nimKey
                            "custom" -> settings.customAiKey
                            else -> ""
                        }
                        val model = when (currentProvider) {
                            "groq" -> settings.groqModel
                            "openrouter" -> settings.openRouterModel
                            "nvidia" -> settings.nimModel
                            "custom" -> settings.customAiModel
                            else -> ""
                        }
                        val endpoint = settings.customAiEndpoint

                        val res = aiRepo.testConnection(
                            provider = currentProvider,
                            apiKey = key,
                            model = model,
                            endpoint = endpoint,
                        )
                        isTesting = false
                        if (res.isSuccess) {
                            val latency = res.getOrNull() ?: 0L
                            testResult = true to "Connection successful! Response time: ${latency}ms"
                            snackbar("AI Connection verified (${latency}ms)")
                        } else {
                            val err = res.exceptionOrNull()?.message ?: "Failed to connect"
                            testResult = false to err
                        }
                    }
                },
                enabled = !isTesting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HarmonixColors.SurfaceHi,
                    contentColor = HarmonixColors.Accent,
                ),
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = HarmonixColors.Accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Testing Connection...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Test Connection", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            // Test Result Badge
            testResult?.let { (success, msg) ->
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (success) Color(0xFF1B382B) else Color(0xFF3B1822))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (success) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                        contentDescription = null,
                        tint = if (success) Color(0xFF22C55E) else Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        msg,
                        color = if (success) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun aiTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = HarmonixColors.Accent,
    unfocusedBorderColor = HarmonixColors.White.copy(alpha = 0.12f),
    focusedContainerColor = HarmonixColors.Surface,
    unfocusedContainerColor = HarmonixColors.Surface,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
)
