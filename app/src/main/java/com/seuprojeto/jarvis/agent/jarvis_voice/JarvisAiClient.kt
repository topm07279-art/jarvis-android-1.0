package com.seuprojeto.jarvis.agent.jarvis_voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class JarvisAiClient(
    private val apiKey: String,
    private val model: String = "gemini-3.5-flash-lite",
    private val systemInstruction: String = "Você é o JARVIS, um assistente pessoal direto, inteligente e prestativo em português do Brasil. Seja claro, conciso e evite enrolação."
) {
    suspend fun ask(prompt: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext "Chave GEMINI_API_KEY em falta."
        }

        val endpoint = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        )
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 30_000
        }

        val payload = JSONObject().apply {
            put(
                "system_instruction",
                JSONObject().apply {
                    put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                }
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
        }

        try {
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }

            if (code !in 200..299) {
                return@withContext "Erro HTTP $code: $body"
            }

            val json = JSONObject(body)
            val candidates = json.optJSONArray("candidates") ?: return@withContext "Sem resposta do modelo."
            val parts = candidates
                .optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return@withContext "Resposta vazia."

            buildString {
                for (i in 0 until parts.length()) {
                    val text = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (text.isNotBlank()) {
                        if (isNotEmpty()) append('\n')
                        append(text)
                    }
                }
            }.ifBlank { "Resposta vazia." }
        } catch (e: Exception) {
            "Erro de rede: ${e.message ?: "falha na conexão"}"
        } finally {
            connection.disconnect()
        }
    }
}
