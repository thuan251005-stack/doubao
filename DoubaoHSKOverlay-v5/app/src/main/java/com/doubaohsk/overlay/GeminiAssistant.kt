package com.doubaohsk.overlay

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object GeminiAssistant {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val FALLBACK_MODELS = listOf(
        "gemini-flash-lite-latest",
        "gemini-flash-latest",
        "gemini-3.5-flash-lite"
    )

    private fun shouldRotate(httpCode: Int, errorMessage: String): Boolean {
        if (httpCode == 429 || httpCode == 401 || httpCode == 403 || httpCode == 404) return true
        val lower = errorMessage.lowercase()
        return lower.contains("quota") ||
            lower.contains("rate") ||
            lower.contains("limit") ||
            lower.contains("expired") ||
            lower.contains("api key") ||
            lower.contains("exhausted") ||
            lower.contains("invalid") ||
            lower.contains("no longer available")
    }

    suspend fun suggestReplies(context: Context, lastChineseSentence: String): String =
        withContext(Dispatchers.IO) {
            val keys = AppPrefs.getApiKeys(context)
            if (keys.isEmpty()) {
                return@withContext "Chưa nhập Gemini API Key trong App (Dịch Việt đang chạy miễn phí bằng Edge Translate; chỉ cần key cho nút Gợi ý trả lời & AI tối ưu đề)."
            }

            val prompt = buildString {
                appendLine("Bạn là gia sư luyện nói tiếng Trung giao tiếp tự nhiên cho người Việt.")
                appendLine("Doubao vừa nói: \"$lastChineseSentence\"")
                appendLine("Hãy gợi ý đúng 2 cách trả lời tiếng Trung ngắn gọn, tự nhiên như người bản xứ nói chuyện ngoài đời:")
                appendLine("1) Cách đơn giản dễ nói")
                appendLine("2) Cách tự nhiên hơn")
                append("Mỗi cách ghi đúng 3 dòng ngắn: Chữ Hán / Pinyin / Nghĩa tiếng Việt. Không giải thích dài.")
            }

            val bodyJson = JSONObject().apply {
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
            val payload = bodyJson.toString()
            val startIdx = AppPrefs.getActiveKeyIndex(context)

            var lastError = ""
            for (model in FALLBACK_MODELS) {
                var modelBusy = false
                for (offset in keys.indices) {
                    // Máy chủ bận thì đổi model, thử key khác cũng vô ích
                    if (modelBusy) break
                    val idx = (startIdx + offset) % keys.size
                    val key = keys[idx]
                    val url =
                        "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"

                    val request = Request.Builder()
                        .url(url)
                        .post(payload.toRequestBody(JSON_MEDIA))
                        .build()

                    try {
                        client.newCall(request).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) {
                                val msg = runCatching {
                                    JSONObject(raw).optJSONObject("error")?.optString("message")
                                }.getOrNull().orEmpty()
                                lastError = "$model / Key #${idx + 1}: ${msg.ifBlank { "HTTP ${resp.code}" }}"
                                if (resp.code >= 500) {
                                    modelBusy = true
                                    return@use
                                }
                                if (shouldRotate(resp.code, msg)) {
                                    return@use
                                } else {
                                    return@withContext "Lỗi Gemini: $lastError"
                                }
                            }

                            val text = JSONObject(raw)
                                .optJSONArray("candidates")
                                ?.optJSONObject(0)
                                ?.optJSONObject("content")
                                ?.optJSONArray("parts")
                                ?.optJSONObject(0)
                                ?.optString("text")
                                ?.trim()

                            if (!text.isNullOrBlank()) {
                                if (idx != startIdx) AppPrefs.setActiveKeyIndex(context, idx)
                                return@withContext text
                            }
                            lastError = "$model / Key #${idx + 1}: Không có phản hồi"
                        }
                    } catch (e: Exception) {
                        // Quá thời gian chờ hoặc lỗi mạng: thử model tiếp theo
                        lastError = "$model: ${e.localizedMessage ?: "lỗi mạng"}"
                        modelBusy = true
                    }
                }
            }

            "Đã thử các model dự phòng nhưng chưa được. Lỗi cuối: $lastError"
        }
}
