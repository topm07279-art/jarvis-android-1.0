package com.seuprojeto.jarvis

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.seuprojeto.jarvis.agent.jarvis_voice.JarvisAiClient
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private companion object {
        const val PREFS_NAME = "jarvis_prefs"
        const val KEY_API_KEY = "GEMINI_API_KEY"
    }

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

        val chaveInicial = obterChaveSalva().ifBlank { BuildConfig.GEMINI_API_KEY }

        setContent {
            MaterialTheme {
                var apiKey by remember { mutableStateOf(chaveInicial) }
                var mostrarDialogo by remember { mutableStateOf(apiKey.isBlank()) }
                var chaveDraft by remember { mutableStateOf(apiKey) }
                var prompt by remember { mutableStateOf("") }
                var response by remember {
                    mutableStateOf(
                        if (apiKey.isBlank()) "Configura a chave Gemini para começar." else "Pronto."
                    )
                }
                var loading by remember { mutableStateOf(false) }

                val aiClient = remember(apiKey) {
                    if (apiKey.isNotBlank()) JarvisAiClient(apiKey) else null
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
                                        response = "Chave guardada."
                                        mostrarDialogo = false
                                    }
                                }
                            ) {
                                Text("Guardar")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { mostrarDialogo = false }) {
                                Text("Cancelar")
                            }
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("JARVIS", style = MaterialTheme.typography.headlineMedium)
                        OutlinedButton(
                            onClick = {
                                chaveDraft = apiKey
                                mostrarDialogo = true
                            }
                        ) {
                            Text("API Key")
                        }
                    }

                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Comando") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !loading && prompt.isNotBlank() && aiClient != null,
                        onClick = {
                            val cliente = aiClient ?: return@Button
                            loading = true
                            lifecycleScope.launch {
                                response = try {
                                    cliente.ask(prompt)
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
