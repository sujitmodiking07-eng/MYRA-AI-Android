
package com.myra.ai

import android.content.Intent
import android.os.Bundle
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.provider.Settings
import android.util.Base64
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
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat

private val Background = Color(0xFF09090D)
private val SurfaceDark = Color(0xFF17171F)
private val NeonRed = Color(0xFF00B7FF)
private val NeonGreen = Color(0xFF67D99A)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) {}

        setContent {
            MyraScreen(
                speak = { text, language ->
                    val locale = if (language == "en-US")
                        Locale.US else Locale("hi", "IN")
                    tts?.language = locale
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "myra")
                },
                openApp = { packageName ->
                    val intent = packageManager.getLaunchIntentForPackage(packageName)
                    if (intent != null) {
                        startActivity(intent)
                        true
                    } else false
                },
                openSettings = {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            )
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

private data class ChatMessage(
    val text: String,
    val fromUser: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyraScreen(
    speak: (String, String) -> Unit,
    openApp: (String) -> Boolean,
    openSettings: () -> Unit
) {
    val messages = remember {
        mutableStateListOf(
            ChatMessage("नमस्ते! मैं MYRA AI हूँ। मुझसे कुछ भी पूछिए।", false)
        )
    }

    var prompt by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var showKeyDialog by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var showApps by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var voiceLanguage by remember { mutableStateOf("hi-IN") }
    var auraOn by remember { mutableStateOf(true) }

    val scope = rememberCoroutineScope()
    val accent = if (auraOn) NeonRed else Color(0xFF358BFF)

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            val command = spoken.lowercase(Locale.ROOT)

            val app = when {
                command.contains("youtube") || command.contains("यूट्यूब") ->
                    "YouTube" to "com.google.android.youtube"
                command.contains("whatsapp") || command.contains("व्हाट्सएप") ->
                    "WhatsApp" to "com.whatsapp"
                command.contains("chrome") ->
                    "Chrome" to "com.android.chrome"
                command.contains("maps") || command.contains("मैप") ->
                    "Google Maps" to "com.google.android.apps.maps"
                command.contains("gmail") ->
                    "Gmail" to "com.google.android.gm"
                else -> null
            }

            when {
                app != null -> {
                    val opened = openApp(app.second)
                    val reply = if (opened)
                        "${app.first} खोल रहा हूँ।"
                    else "${app.first} फोन में नहीं मिला।"
                    messages.add(ChatMessage(reply, false))
                    speak(reply, voiceLanguage)
                }

                command.contains("time") ||
                command.contains("समय") ||
                command.contains("टाइम") -> {
                    val time = SimpleDateFormat(
                        "hh:mm a", Locale.getDefault()
                    ).format(Date())
                    val reply = "अभी समय $time है।"
                    messages.add(ChatMessage(reply, false))
                    speak(reply, voiceLanguage)
                }

                command.contains("date") ||
                command.contains("तारीख") -> {
                    val date = SimpleDateFormat(
                        "dd MMMM yyyy", Locale.getDefault()
                    ).format(Date())
                    val reply = "आज की तारीख $date है।"
                    messages.add(ChatMessage(reply, false))
                    speak(reply, voiceLanguage)
                }

                command.contains("settings") ||
                command.contains("सेटिंग") -> {
                    val reply = "फोन सेटिंग खोल रहा हूँ।"
                    messages.add(ChatMessage(reply, false))
                    speak(reply, voiceLanguage)
                    openSettings()
                }

                else -> prompt = spoken
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            if (apiKey.isBlank()) {
                showKeyDialog = true
            } else {
                messages.add(ChatMessage("📷 तस्वीर का विश्लेषण करें", true))
                busy = true
                scope.launch {
                    val reply = askGemini(
                        apiKey,
                        "इस तस्वीर को देखकर हिंदी में विस्तार से बताइए।",
                        bitmap
                    )
                    messages.add(ChatMessage(reply, false))
                    busy = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Background,
            surface = SurfaceDark,
            primary = accent
        )
    ) {
        Scaffold(
            containerColor = Background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("MYRA AI", color = Color.White, fontSize = 22.sp)
                            Text(
                                "YOUR PERSONAL AI ASSISTANT",
                                color = NeonGreen,
                                fontSize = 10.sp
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Tune, "Aura Settings", tint = Color.White)
                        }
                        IconButton(onClick = { showKeyDialog = true }) {
                            Icon(Icons.Default.Key, "API Key", tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Background
                    )
                )
            },
            bottomBar = {
                Row(
                    Modifier.fillMaxWidth()
                        .background(SurfaceDark)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        val intent = Intent(
                            RecognizerIntent.ACTION_RECOGNIZE_SPEECH
                        ).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE,
                                voiceLanguage
                            )
                            putExtra(
                                RecognizerIntent.EXTRA_PROMPT,
                                "MYRA को बोलकर बताइए"
                            )
                        }
                        speechLauncher.launch(intent)
                    }) {
                        Icon(Icons.Default.Mic, "Voice", tint = accent)
                    }

                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("MYRA से कुछ पूछें...") },
                        maxLines = 3
                    )

                    IconButton(
                        enabled = !busy && prompt.isNotBlank(),
                        onClick = {
                            val question = prompt.trim()
                            prompt = ""
                            messages.add(ChatMessage(question, true))

                            if (apiKey.isBlank()) {
                                showKeyDialog = true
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
                        Icon(Icons.Default.Send, "Send", tint = accent)
                    }
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp)
            ) {
                Spacer(Modifier.height(12.dp))

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = SurfaceDark
                    ),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(78.dp)
                                .background(
                                    accent.copy(alpha = 0.15f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.GraphicEq,
                                null,
                                tint = accent,
                                modifier = Modifier.size(46.dp)
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (busy) "MYRA सोच रही है..." else "MYRA AI ASSISTANT",
                            color = Color.White
                        )
                        Text(
                            "Hindi • English • Gemini AI",
                            color = NeonGreen,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("AI CHAT", color = NeonGreen, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages) { item ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (item.fromUser)
                                Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                color = if (item.fromUser)
                                    Color(0xFF39202A) else SurfaceDark,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(item.text, color = Color.White)

                                    if (!item.fromUser) {
                                        TextButton(onClick = {
                                            speak(item.text, voiceLanguage)
                                        }) {
                                            Icon(
                                                Icons.Default.VolumeUp,
                                                null,
                                                tint = NeonGreen
                                            )
                                            Text(" सुनें", color = NeonGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (busy) {
                        item {
                            CircularProgressIndicator(color = accent)
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { cameraLauncher.launch(null) },
                        label = { Text("Lens", fontSize = 10.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.CameraAlt, null)
                        }
                    )

                    AssistChip(
                        onClick = { showApps = true },
                        label = { Text("Apps", fontSize = 10.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Apps, null)
                        }
                    )

                    AssistChip(
                        onClick = { showSettings = true },
                        label = { Text("Aura", fontSize = 10.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Tune, null)
                        }
                    )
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
                        Text("अपनी Gemini API key यहाँ डालें।")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key") },
                            visualTransformation =
                                PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password
                            ),
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showKeyDialog = false
                    }) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showKeyDialog = false
                    }) {
                        Text("Later")
                    }
                },
                containerColor = SurfaceDark
            )
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("MYRA Aura Control") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Voice Language")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                voiceLanguage = "hi-IN"
                            }) {
                                Text("हिंदी")
                            }
                            Button(onClick = {
                                voiceLanguage = "en-US"
                            }) {
                                Text("English")
                            }
                        }

                        Text("Aura Theme")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Aura Glow")
                            Spacer(Modifier.weight(1f))
                            Switch(
                                checked = auraOn,
                                onCheckedChange = { auraOn = it }
                            )
                        }

                        TextButton(onClick = openSettings) {
                            Icon(Icons.Default.Settings, null)
                            Text(" Phone Settings")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showSettings = false
                    }) {
                        Text("Done")
                    }
                },
                containerColor = SurfaceDark
            )
        }

        if (showApps) {
            AlertDialog(
                onDismissRequest = { showApps = false },
                title = { Text("Open Apps") },
                text = {
                    Column {
                        val apps = listOf(
                            "YouTube" to "com.google.android.youtube",
                            "WhatsApp" to "com.whatsapp",
                            "Chrome" to "com.android.chrome",
                            "Gmail" to "com.google.android.gm",
                            "Google Maps" to "com.google.android.apps.maps"
                        )

                        apps.forEach { (name, packageName) ->
                            TextButton(onClick = {
                                val opened = openApp(packageName)
                                if (!opened) {
                                    messages.add(
                                        ChatMessage(
                                            "$name आपके फोन में नहीं मिला।",
                                            false
                                        )
                                    )
                                }
                                showApps = false
                            }) {
                                Text("Open $name")
                            }
                        }

                        TextButton(onClick = {
                            showApps = false
                            openSettings()
                        }) {
                            Text("Phone Settings")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showApps = false
                    }) {
                        Text("Close")
                    }
                },
                containerColor = SurfaceDark
            )
        }
    }
}

private suspend fun askGemini(
    apiKey: String,
    question: String,
    bitmap: Bitmap? = null
): String = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null

    try {
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=$encodedKey"
        )

        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 40000
            doOutput = true
            setRequestProperty(
                "Content-Type",
                "application/json; charset=UTF-8"
            )
        }

        val parts = JSONArray().put(
            JSONObject().put("text", question)
        )

        if (bitmap != null) {
            val output = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)
            val imageData = Base64.encodeToString(
                output.toByteArray(),
                Base64.NO_WRAP
            )

            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", imageData)
                )
            )
        }

        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put("parts", parts)
                )
            )
        }

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val response = stream.bufferedReader().use { it.readText() }
        val json = JSONObject(response)

        if (code !in 200..299) {
            "Gemini error: " +
                (json.optJSONObject("error")
                    ?.optString("message")
                    ?: "Request failed")
        } else {
            json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?: "जवाब नहीं मिला। फिर कोशिश करें।"
        }
    } catch (e: Exception) {
        "Network error: ${
            e.localizedMessage ?: "कनेक्शन नहीं हो पाया"
        }"
    } finally {
        connection?.disconnect()
    }
}

