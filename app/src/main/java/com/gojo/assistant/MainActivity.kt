package com.gojo.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Night = Color(0xFF080B16)
private val Panel = Color(0xFF121A2B)
private val Cyan = Color(0xFF55D6FF)
private val Violet = Color(0xFF9A7BFF)
private val Muted = Color(0xFF9AA8C0)

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GojoApp() }
    }
}

@Composable
private fun GojoApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = remember {
        mutableStateListOf(
            ChatMessage("GOJO online. Configure your AI provider in Settings to begin.", false)
        )
    }
    var input by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(loadSecret(context, "gemini_key")) }
    var model by remember { mutableStateOf(loadSecret(context, "gemini_model").ifBlank { "gemini-2.0-flash" }) }
    var showSettings by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(if (apiKey.isBlank()) "LOCAL MODE · API NOT CONFIGURED" else "READY · GEMINI CONFIGURED") }
    val listState = rememberLazyListState()
    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                // Android system speech engine is ready.
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) input = spoken
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to GOJO")
            }
            runCatching { speechLauncher.launch(intent) }
                .onFailure { status = "Speech recognition is unavailable on this device" }
        } else status = "Microphone permission denied"
    }

    fun sendMessage(raw: String) {
        val prompt = raw.trim()
        if (prompt.isEmpty() || busy) return
        messages.add(ChatMessage(prompt, true))
        input = ""
        busy = true
        scope.launch {
            val answer = if (apiKey.isBlank()) {
                "I'm in local mode. Open Settings and add your Gemini API key to enable AI responses."
            } else {
                runCatching { GeminiClient.generate(apiKey, model, prompt) }
                    .getOrElse { "Connection error: ${it.message ?: "Please check your network and API settings."}" }
            }
            messages.add(ChatMessage(answer, false))
            busy = false
            status = if (apiKey.isBlank()) "LOCAL MODE · API NOT CONFIGURED" else "READY · GEMINI CONFIGURED"
            if (answer.isNotBlank()) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "gojo-reply")
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Night) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF101A32), Night)))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(Brush.linearGradient(listOf(Cyan, Violet)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("G", color = Night, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("GOJO AI", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(status, color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
                    }
                    OutlinedButton(
                        onClick = { showSettings = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Cyan)
                    ) { Text("SETTINGS") }
                }

                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .background(Panel, RoundedCornerShape(22.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .background(Brush.linearGradient(listOf(Violet, Cyan)), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (busy) CircularProgressIndicator(
                                modifier = Modifier.size(30.dp),
                                color = Night,
                                strokeWidth = 3.dp
                            ) else Text("✦", color = Night, fontSize = 30.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(if (busy) "THINKING" else "PERSONAL AI ASSISTANT", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                    }
                }

                Spacer(Modifier.height(14.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { message ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.88f)
                                    .background(
                                        if (message.fromUser) Color(0xFF26365A) else Panel,
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(14.dp)
                            ) {
                                Text(if (message.fromUser) "YOU" else "GOJO", color = if (message.fromUser) Cyan else Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(5.dp))
                                Text(message.text, color = Color(0xFFEAF1FF), fontSize = 14.sp, lineHeight = 20.sp)
                            }
                        }
                    }
                }
                LaunchedEffect(messages.size) {
                    if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Panel, RoundedCornerShape(20.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = Brush.verticalGradient(listOf(Cyan, Violet)),
                        decorationBox = { inner ->
                            Box {
                                if (input.isEmpty()) Text("Ask GOJO anything…", color = Muted, fontSize = 14.sp)
                                inner()
                            }
                        }
                    )
                    TextButton(onClick = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to GOJO")
                            }
                            runCatching { speechLauncher.launch(intent) }
                                .onFailure { status = "Speech recognition is unavailable" }
                        } else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) { Text("🎙", fontSize = 20.sp) }
                    Button(
                        onClick = { sendMessage(input) },
                        enabled = input.isNotBlank() && !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("SEND") }
                }
                Spacer(Modifier.height(5.dp))
                Text("Your API key is stored using Android encrypted preferences.", color = Muted, fontSize = 10.sp)
            }
        }
    }

    if (showSettings) {
        var draftKey by remember { mutableStateOf(apiKey) }
        var draftModel by remember { mutableStateOf(model) }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = Panel,
            title = { Text("AI PROVIDER", color = Color.White) },
            text = {
                Column {
                    Text("Gemini API key", color = Muted, fontSize = 12.sp)
                    BasicTextField(
                        value = draftKey,
                        onValueChange = { draftKey = it },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Model name", color = Muted, fontSize = 12.sp)
                    BasicTextField(
                        value = draftModel,
                        onValueChange = { draftModel = it },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                    )
                    Text("Get an API key from Google AI Studio. Never share it.", color = Muted, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    apiKey = draftKey.trim()
                    model = draftModel.trim().ifBlank { "gemini-2.0-flash" }
                    saveSecret(context, "gemini_key", apiKey)
                    saveSecret(context, "gemini_model", model)
                    status = if (apiKey.isBlank()) "LOCAL MODE · API NOT CONFIGURED" else "READY · GEMINI CONFIGURED"
                    showSettings = false
                }) { Text("SAVE", color = Cyan) }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) { Text("CANCEL", color = Muted) }
            }
        )
    }
}

private object GeminiClient {
    suspend fun generate(apiKey: String, model: String, prompt: String): String = withContext(Dispatchers.IO) {
        val safeModel = model.trim().ifBlank { "gemini-2.0-flash" }
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/${Uri.encode(safeModel)}:generateContent?key=${Uri.encode(apiKey)}"
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val body = JSONObject()
                .put("contents", org.json.JSONArray().put(
                    JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))
                ))
                .toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(response).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IllegalStateException(detail?.takeIf { it.isNotBlank() } ?: "Gemini request failed (HTTP $code)")
            }
            val json = JSONObject(response)
            json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.takeIf { it.isNotBlank() }
                ?: "The AI provider returned an empty response."
        } finally {
            connection.disconnect()
        }
    }
}

private fun loadSecret(context: Context, name: String): String = runCatching {
    val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    val prefs = EncryptedSharedPreferences.create(
        context,
        "gojo_private_settings",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    prefs.getString(name, "").orEmpty()
}.getOrDefault("")

private fun saveSecret(context: Context, name: String, value: String) {
    runCatching {
        val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        val prefs = EncryptedSharedPreferences.create(
            context,
            "gojo_private_settings",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        prefs.edit().putString(name, value).apply()
    }
}
