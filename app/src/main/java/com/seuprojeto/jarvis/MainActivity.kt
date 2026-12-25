package com.seuprojeto.jarvis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.seuprojeto.jarvis.agent.jarvis_voice.JarvisAiClient
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val aiClient by lazy { JarvisAiClient(BuildConfig.GEMINI_API_KEY) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var prompt by remember { mutableStateOf("") }
                var response by remember { mutableStateOf("Pronto.") }
                var loading by remember { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("JARVIS", style = MaterialTheme.typography.headlineMedium)

                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Comando") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !loading && prompt.isNotBlank(),
                        onClick = {
                            loading = true
                            lifecycleScope.launch {
                                response = try {
                                    aiClient.ask(prompt)
                                } catch (e: Exception) {
                                    "Erro: ${e.message ?: "falha na resposta"}"
                                }
                                loading = false
                            }
                        }
                    ) {
                        Text(if (loading) "A processar..." else "Enviar")
                    }

                    Text(response)
                }
            }
        }
    }
}
