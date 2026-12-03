package com.myra.ai

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private val Background = Color(0xFF09090D)
private val SurfaceDark = Color(0xFF17171F)
private val NeonRed = Color(0xFFFF3155)
private val NeonGreen = Color(0xFF67D99A)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("hi", "IN")
            }
        }
        setContent {
            MyraScreen(
                speak = { text -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "myra") }
            )
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

private data class ChatMessage(val text: String, val fromUser: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyraScreen(speak: (String) -> Unit) {
    val messages = remember {
        mutableStateListOf(ChatMessage("नमस्ते! मैं MYRA AI हूँ। मुझसे कुछ भी पूछिए।", false))
    }
    var prompt by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var showKeyDialog by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var voiceLanguage by remember { mutableStateOf("hi-IN") }
    val scope = rememberCoroutineScope()

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) prompt = spoken
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Background, surface = SurfaceDark, primary = NeonRed
    )) {
        Scaffold(
            containerColor = Background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("MYRA AI", color = Color.White, fontSize = 22.sp)
                            Text("YOUR PERSONAL AI ASSISTANT", color = NeonGreen, fontSize = 10.sp)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showKeyDialog = true }) {
                            Icon(Icons.Default.Key, "API key", tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Background)
                )
            },
            bottomBar = {
                Row(
                    Modifier.fillMaxWidth().background(SurfaceDark).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLanguage)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "MYRA को बोलकर बताइए")
                        }
                        speechLauncher.launch(intent)
                    }) {
                        Icon(Icons.Default.Mic, "Speak", tint = NeonRed)
                    }
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("MYRA से कुछ पूछें...") },
                        maxLines = 4
                    )
                    IconButton(
                        enabled = !busy && prompt.isNotBlank(),
                        onClick = {
                            val question = prompt.trim()
                            prompt = ""
                            messages.add(ChatMessage(question, true))
                            if (apiKey.isBlank()) {
                                messages.add(ChatMessage("पहले ऊपर Key बटन से Gemini API key जोड़ें।", false))
                            } else {
                                busy = true
                                scope.launch {
                                    val reply = askGemini(apiKey, question)
                                    messages.add(ChatMessage(reply, false))
                                    busy = false
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Send, "Send", tint = NeonRed)
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(82.dp).background(NeonRed.copy(alpha = .13f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.GraphicEq, null, tint = NeonRed, modifier = Modifier.size(48.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(if (busy) "MYRA सोच रही है..." else "VOICE & AI CHAT", color = Color.White)
                        Text("Hindi • English • Hinglish", color = NeonGreen, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("CHAT", color = NeonGreen, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { item ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (item.fromUser) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                color = if (item.fromUser) Color(0xFF39202A) else SurfaceDark,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(item.text, color = Color.White)
                                    if (!item.fromUser) {
                                        TextButton(onClick = { speak(item.text) }) {
                                            Icon(Icons.Default.VolumeUp, null, tint = NeonGreen)
                                            Text(" सुनें", color = NeonGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (busy) item { CircularProgressIndicator(color = NeonRed) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FeatureChip("Deep Research", Icons.Default.Search)
                    FeatureChip("Visual Lens", Icons.Default.CameraAlt)
                    FeatureChip("Aura Control", Icons.Default.Tune)
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (showKeyDialog) {
            AlertDialog(
                onDismissRequest = { showKeyDialog = false },
                title = { Text("Gemini API Key") },
                text = {
                    Column {
                        Text("अपनी API key यहाँ डालें। यह इस ऐप session में ही रखी जाएगी; ऐप बंद करने पर फिर डालनी होगी।")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API key") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showKeyDialog = false }) { Text("Save for this session") }
                },
                dismissButton = {
                    TextButton(onClick = { showKeyDialog = false }) { Text("Later") }
                },
                containerColor = SurfaceDark,
                titleContentColor = Color.White,
                textContentColor = Color.LightGray
            )
        }
    }
}

@Composable
private fun FeatureChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    AssistChip(
        onClick = { },
        label = { Text(label, fontSize = 10.sp) },
        leadingIcon = { Icon(icon, null, modifier = Modifier.size(14.dp)) },
        colors = AssistChipDefaults.assistChipColors(
            labelColor = Color.White,
            leadingIconContentColor = NeonGreen
        )
    )
}

private suspend fun askGemini(apiKey: String, question: String): String =
    withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$encodedKey")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val body = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().put(
                    "parts", JSONArray().put(JSONObject().put("text", question))
                )))
            }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            val json = JSONObject(response)
            if (connection.responseCode !in 200..299) {
                "Gemini error: " + (json.optJSONObject("error")?.optString("message") ?: "Request failed")
            } else {
                json.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?: "जवाब नहीं मिला। कृपया फिर कोशिश करें।"
            }
        } catch (e: Exception) {
            "Network error: ${e.localizedMessage ?: "कनेक्शन नहीं हो पाया"}"
        } finally {
            connection?.disconnect()
        }
    }
