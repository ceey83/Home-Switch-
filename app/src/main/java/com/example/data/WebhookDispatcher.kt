package com.example.data

import com.example.model.WebhookMethod
import com.example.model.WebhookStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class WebhookDispatchResult(
    val status: WebhookStatus,
    val detail: String
)

class WebhookDispatcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()
) {
    suspend fun dispatch(
        url: String,
        method: WebhookMethod,
        powerOn: Boolean,
        deviceName: String
    ): WebhookDispatchResult {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            return WebhookDispatchResult(WebhookStatus.NONE, "")
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return WebhookDispatchResult(WebhookStatus.FAILED, "Invalid URL scheme")
        }

        return withContext(Dispatchers.IO) {
            try {
                val requestBuilder = Request.Builder().url(trimmed)
                if (method == WebhookMethod.POST) {
                    val jsonPayload = """{"device":"${deviceName.replace("\"", "")}","powerOn":$powerOn}"""
                    val body = jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType())
                    requestBuilder.post(body)
                } else {
                    requestBuilder.get()
                }
                client.newCall(requestBuilder.build()).execute().use { response ->
                    if (response.isSuccessful) {
                        WebhookDispatchResult(WebhookStatus.SUCCESS, "HTTP ${response.code}")
                    } else {
                        WebhookDispatchResult(WebhookStatus.FAILED, "HTTP ${response.code}")
                    }
                }
            } catch (e: Exception) {
                WebhookDispatchResult(
                    WebhookStatus.FAILED,
                    e.localizedMessage?.take(48) ?: "Unreachable"
                )
            }
        }
    }
}
