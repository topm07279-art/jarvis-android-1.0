package com.seuprojeto.jarvis

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

enum class VoiceProfile(
    val displayName: String,
    val pitch: Float,
    val speechRate: Float,
    val accentColor: Color
) {
    JARVIS(
        displayName = "Jarvis",
        pitch = 0.92f,
        speechRate = 1.05f,
        accentColor = Color(0xFF00E5FF)
    ),
    ULTRON(
        displayName = "Ultron",
        pitch = 0.62f,
        speechRate = 0.85f,
        accentColor = Color(0xFFFF3D57)
    )
}

private class AssistantAudioEngine(
    private val context: ComponentActivity,
    private val onAmplitude: (Float) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var ttsReady = false
    private var audioRecord: AudioRecord? = null
    private var recordJob: Job? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("pt", "BR")
            ttsReady = true
        }
    }

    fun speak(text: String, profile: VoiceProfile) {
        if (!ttsReady) return
        tts?.setPitch(profile.pitch)
        tts?.setSpeechRate(profile.speechRate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_utt")
    }

    fun startRecording(scope: kotlinx.coroutines.CoroutineScope) {
        if (recordJob?.isActive == true) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val sampleRate = 16000
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuffer
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return
        }

        audioRecord = recorder
        recorder.startRecording()

        recordJob = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(512)
            while (isActive) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    var peak = 0
                    for (i in 0 until read) {
                        val v = abs(buffer[i].toInt())
                        if (v > peak) peak = v
                    }
                    val normalized = (peak / 32767f).coerceIn(0f, 1f)
                    withContext(Dispatchers.Main) { onAmplitude(normalized) }
                }
            }
        }
    }

    fun stopRecording() {
        recordJob?.cancel()
        recordJob = null
        audioRecord?.run {
            try { stop() } catch (_: IllegalStateException) {}
            release()
        }
        audioRecord = null
        onAmplitude(0f)
    }

    fun release() {
        stopRecording()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

class MainActivity : ComponentActivity() {
    private var engine: AssistantAudioEngine? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val audioEngine = AssistantAudioEngine(this) {}
        engine = audioEngine

        setContent {
            JarvisAssistantScreen(engine = audioEngine)
        }
    }

    override fun onDestroy() {
        engine?.release()
        engine = null
        super.onDestroy()
    }
}

@Composable
private fun JarvisAssistantScreen(engine: AssistantAudioEngine) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedProfile by remember { mutableStateOf(VoiceProfile.JARVIS) }
    var isListening by remember { mutableStateOf(false) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Sistemas prontos.") }

    val animatedAmp by animateFloatAsState(
        targetValue = if (isListening) amplitude.coerceAtLeast(0.12f) else 0.05f,
        animationSpec = tween(durationMillis = 90),
        label = "amp"
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isListening = true
            statusText = "Ouvindo..."
            engine.startRecording(scope)
        } else {
            statusText = "Permissão de microfone negada."
        }
    }

    DisposableEffect(Unit) {
        onDispose { engine.stopRecording() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0D12))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            VoiceProfile.entries.forEach { profile ->
                val isSelected = profile == selectedProfile
                Button(
                    onClick = {
                        selectedProfile = profile
                        val msg = "${profile.displayName} online."
                        statusText = msg
                        engine.speak(msg, profile)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) profile.accentColor else Color(0xFF181E26)
                    )
                ) {
                    Text(
                        text = profile.displayName,
                        color = if (isSelected) Color(0xFF0A0D12) else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(210.dp)
                    .clip(CircleShape)
                    .background(
                        if (isListening) selectedProfile.accentColor.copy(alpha = 0.16f)
                        else Color(0xFF141A22)
                    ),
                contentAlignment = Alignment.Center
            ) {
                WaveBars(
                    level = animatedAmp,
                    color = selectedProfile.accentColor,
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(90.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = statusText,
                color = Color(0xFFE6EDF3),
                fontSize = 15.sp
            )
        }

        Box(
            modifier = Modifier
                .padding(bottom = 44.dp)
                .size(84.dp)
                .clip(CircleShape)
                .background(if (isListening) Color(0xFFFF3D57) else selectedProfile.accentColor)
                .clickable {
                    if (isListening) {
                        engine.stopRecording()
                        isListening = false
                        val reply = "Comando recebido pelo ${selectedProfile.displayName}."
                        statusText = reply
                        engine.speak(reply, selectedProfile)
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            isListening = true
                            statusText = "Ouvindo..."
                            engine.startRecording(scope)
                        } else {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isListening) "PARAR" else "REC",
                color = Color(0xFF0A0D12),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun WaveBars(
    level: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val multipliers = listOf(0.35f, 0.65f, 1.0f, 0.78f, 0.45f)
    Canvas(modifier = modifier) {
        val count = multipliers.size
        val gap = 12.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4.dp.toPx())

        multipliers.forEachIndexed { idx, m ->
            val h = (size.height * (level * m).coerceIn(0.12f, 1f))
            val x = idx * (barWidth + gap)
            val y = (size.height - h) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
