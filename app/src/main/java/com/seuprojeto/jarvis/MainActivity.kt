package com.seuprojeto.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.seuprojeto.jarvis.agent.jarvis_voice.JarvisAiClient
import kotlinx.coroutines.launch
import java.util.Locale

private data class ChatMessage(
    val id: Long,
    val fromUser: Boolean,
    val text: String
)

private val JarvisDarkColors = darkColorScheme(
    primary = Color(0xFF00E5FF),
    secondary = Color(0xFF38BDF8),
    background = Color(0xFF060B14),
    surface = Color(0xFF0D1626),
    onPrimary = Color(0xFF031018),
    onBackground = Color(0xFFE6F1FF),
    onSurface = Color(0xFFE6F1FF)
)

class MainActivity : ComponentActivity() {

    private companion object {
        const val PREFS_NAME = "jarvis_prefs"
        const val KEY_API_KEY = "GEMINI_API_KEY"
    }

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private fun obterChaveSalva(): String {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_API_KEY, "").orEmpty().trim()
    }

    private fun guardarChave(novaChave: String) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_API_KEY, novaChave.trim()).apply()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("pt", "BR")
                ttsReady = true
            }
        }

        val chaveInicial = obterChaveSalva().ifBlank { BuildConfig.GEMINI_API_KEY }

        setContent {
            MaterialTheme(colorScheme = JarvisDarkColors) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val listState = rememberLazyListState()

                var apiKey by remember { mutableStateOf(chaveInicial) }
                var mostrarDialogo by remember { mutableStateOf(apiKey.isBlank()) }
                var chaveDraft by remember { mutableStateOf(apiKey) }

                var prompt by remember { mutableStateOf("") }
                var loading by remember { mutableStateOf(false) }
                var vozAtiva by remember { mutableStateOf(true) }
                var exigirChamada by remember { mutableStateOf(true) }
                var jarvisAcordado by remember { mutableStateOf(false) }

                val messages = remember {
                    mutableStateListOf(
                        ChatMessage(
                            id = 1L,
                            fromUser = false,
                            text = if (apiKey.isBlank()) {
                                "Sistemas em espera. Configure a API Key para iniciar."
                            } else {
                                "JARVIS online. Diga ou digite \"Jarvis, acordar\" para ativar."
                            }
                        )
                    )
                }

                val aiClient = remember(apiKey) {
                    if (apiKey.isNotBlank()) JarvisAiClient(apiKey) else null
                }

                fun falar(texto: String) {
                    if (!vozAtiva || !ttsReady) return
                    val limpo = texto.replace("*", "").replace("#", "").take(450)
                    tts?.speak(limpo, TextToSpeech.QUEUE_FLUSH, null, "jarvis_msg")
                }

                fun enviarComando(textoBruto: String) {
                    val texto = textoBruto.trim()
                    if (texto.isEmpty() || loading) return

                    val msgId = System.nanoTime()
                    messages.add(ChatMessage(msgId, true, texto))
                    prompt = ""

                    val lower = texto.lowercase(Locale("pt", "BR"))
                    val chamouNome = lower.startsWith("jarvis") ||
                        lower.startsWith("ei jarvis") ||
                        lower.startsWith("ok jarvis") ||
                        lower.contains("acordar")

                    if (chamouNome) {
                        jarvisAcordado = true
                        val comandoSemWake = texto
                            .replace(Regex("^(ei\\s+|ok\\s+)?jarvis[,:\\s-]*", RegexOption.IGNORE_CASE), "")
                            .trim()

                        if (comandoSemWake.isBlank() || comandoSemWake.equals("acordar", ignoreCase = true)) {
                            val resposta = "Estou acordado, senhor. Como posso ajudar?"
                            messages.add(ChatMessage(msgId + 1, false, resposta))
                            falar(resposta)
                            return
                        }
                    }

                    if (exigirChamada && !jarvisAcordado && !chamouNome) {
                        val espera = "Em espera. Diga \"Jarvis, acordar\" ou desative o modo de chamada."
                        messages.add(ChatMessage(msgId + 1, false, espera))
                        return
                    }

                    val cliente = aiClient
                    if (cliente == null) {
                        messages.add(ChatMessage(msgId + 1, false, "Configure a API Key primeiro."))
                        mostrarDialogo = true
                        return
                    }

                    loading = true
                    scope.launch {
                        val resposta = try {
                            cliente.ask(texto)
                        } catch (e: Exception) {
                            "Erro: ${e.message ?: "falha na resposta"}"
                        }
                        messages.add(ChatMessage(System.nanoTime(), false, resposta))
                        loading = false
                        falar(resposta)
                    }
                }

                val speechLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    if (result.resultCode == RESULT_OK) {
                        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        val falado = matches?.firstOrNull().orEmpty()
                        if (falado.isNotBlank()) {
                            enviarComando(falado)
                        }
                    }
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o JARVIS...")
                        }
                        speechLauncher.launch(intent)
                    } else {
                        messages.add(ChatMessage(System.nanoTime(), false, "Permissão de microfone negada."))
                    }
                }

                LaunchedEffect(messages.size) {
                    if (messages.isNotEmpty()) {
                        listState.animateScrollToItem(messages.size - 1)
                    }
                }

                DisposableEffect(Unit) {
                    onDispose {
                        tts?.stop()
                        tts?.shutdown()
                    }
                }

                if (mostrarDialogo) {
                    AlertDialog(
                        onDismissRequest = { mostrarDialogo = false },
                        title = { Text("Chave da API Gemini") },
                        text = {
                            OutlinedTextField(
                                value = chaveDraft,
                                onValueChange = { chaveDraft = it },
                                label = { Text("GEMINI_API_KEY") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    val limpa = chaveDraft.trim()
                                    if (limpa.isNotEmpty()) {
                                        guardarChave(limpa)
                                        apiKey = limpa
                                        mostrarDialogo = false
                                        messages.add(ChatMessage(System.nanoTime(), false, "Chave atualizada."))
                                    }
                                }
                            ) { Text("Guardar") }
                        },
                        dismissButton = {
                            TextButton(onClick = { mostrarDialogo = false }) { Text("Cancelar") }
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Capa / Cabeçalho com logo HUD do JARVIS
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                JarvisCoreLogo(
                                    active = jarvisAcordado || loading,
                                    modifier = Modifier.size(54.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        "J.A.R.V.I.S",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp,
                                        color = Color(0xFF00E5FF)
                                    )
                                    Text(
                                        when {
                                            loading -> "Processando..."
                                            jarvisAcordado -> "Acordado • Pronto"
                                            else -> "Em espera"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    chaveDraft = apiKey
                                    mostrarDialogo = true
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("API Key", fontSize = 12.sp)
                            }
                        }
                    }

                    // Controles rápidos
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exigirChamada = !exigirChamada },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Text(
                                if (exigirChamada) "Wake: ON" else "Wake: OFF",
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                vozAtiva = !vozAtiva
                                if (!vozAtiva) tts?.stop()
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Text(if (vozAtiva) "Voz: ON" else "Voz: OFF", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                messages.clear()
                                jarvisAcordado = false
                                messages.add(ChatMessage(System.nanoTime(), false, "Histórico limpo."))
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("Limpar", fontSize = 12.sp)
                        }
                    }

                    // Lista rolável do chat
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            ChatBubble(message = msg)
                        }
                        if (loading) {
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(6.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("JARVIS pensando...", color = Color(0xFF94A3B8), fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    // Barra inferior fixa (Microfone + Comando + Enviar)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                                    }
                                    speechLauncher.launch(intent)
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.size(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490))
                        ) {
                            Text("MIC", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }

                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            placeholder = { Text("Ex: Jarvis, acordar") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF00E5FF),
                                unfocusedBorderColor = Color(0xFF334155)
                            )
                        )

                        Button(
                            enabled = !loading && prompt.isNotBlank(),
                            onClick = { enviarComando(prompt) },
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text("Enviar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisCoreLogo(active: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "jarvis_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 700 else 1600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val accent = if (active) Color(0xFF00E5FF) else Color(0xFF38BDF8)

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.35f * pulse), Color.Transparent),
                center = center,
                radius = maxR
            ),
            radius = maxR,
            center = center
        )
        drawCircle(
            color = accent.copy(alpha = 0.9f),
            radius = maxR * 0.78f,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )
        drawCircle(
            color = accent.copy(alpha = 0.45f),
            radius = maxR * 0.52f * pulse,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.9f),
            radius = maxR * 0.18f,
            center = center
        )
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
val align = if (message.fromUser) Alignment.CenterEnd else Alignment.CenterStart

    val bg = if (message.fromUser) Color(0xFF1D4ED8) else Color(0xFF111C30)
    val shape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (message.fromUser) 16.dp else 4.dp,
        bottomEnd = if (message.fromUser) 4.dp else 16.dp
    )

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = align) {
        Surface(
            color = bg,
            shape = shape,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                text = message.text,
                color = Color(0xFFE6F1FF),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}
