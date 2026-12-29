package eu.kanade.tachiyomi.data.backup.telegram

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TelegramBackupClient internal constructor(
    private val httpClient: OkHttpClient,
    private val json: Json,
) {
    @Inject
    constructor(
        networkHelper: NetworkHelper,
        json: Json,
    ) : this(
        httpClient = networkHelper.client.newBuilder()
            .apply {
                // Ensure Bot Token URLs are never written to HTTP verbose logging interceptors.
                interceptors().removeAll { it is HttpLoggingInterceptor }
                networkInterceptors().removeAll { it is HttpLoggingInterceptor }
            }
            .connectTimeout(30.seconds)
            .readTimeout(60.seconds)
            .writeTimeout(120.seconds)
            .callTimeout(5.minutes)
            .build(),
        json = json,
    )

    sealed interface SendResult {
        data object Success : SendResult
        data class RetryableError(val message: String, val httpCode: Int? = null) : SendResult
        data class PermanentError(val message: String, val httpCode: Int? = null) : SendResult
    }

    suspend fun testConnection(botToken: String, chatId: String): SendResult = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        val chat = chatId.trim()
        if (token.isEmpty()) {
            return@withContext SendResult.PermanentError("Bot Token belum diisi")
        }
        if (chat.isEmpty()) {
            return@withContext SendResult.PermanentError("Chat ID belum diisi")
        }

        val payload = json.encodeToString(
            SendMessageRequest(
                chatId = chat,
                text = "✅ Tes koneksi ZoMics berhasil! Auto backup ke Telegram siap digunakan.",
            ),
        )
        val request = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendMessage")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executeTelegramCall(request, token)
    }

    suspend fun sendBackupDocument(
        botToken: String,
        chatId: String,
        file: File,
        fileName: String,
        caption: String,
    ): SendResult = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        val chat = chatId.trim()
        if (token.isEmpty()) {
            return@withContext SendResult.PermanentError("Bot Token belum diisi")
        }
        if (chat.isEmpty()) {
            return@withContext SendResult.PermanentError("Chat ID belum diisi")
        }
        if (!file.exists() || !file.isFile) {
            return@withContext SendResult.PermanentError("File cadangan tidak ditemukan")
        }

        val sizeBytes = file.length()
        if (sizeBytes > TELEGRAM_MAX_UPLOAD_BYTES) {
            val sizeMb = String.format(Locale.US, "%.1f", sizeBytes / (1024.0 * 1024.0))
            return@withContext SendResult.PermanentError(
                message = "Ukuran cadangan ($sizeMb MB) melebihi batas unggahan Telegram Bot API (50 MB).",
                httpCode = 413,
            )
        }

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chat)
            .addFormDataPart("caption", caption)
            .addFormDataPart(
                "document",
                fileName,
                file.asRequestBody(OCTET_STREAM_MEDIA_TYPE),
            )
            .build()

        val request = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendDocument")
            .post(body)
            .build()

        executeTelegramCall(request, token)
    }

    private fun executeTelegramCall(request: Request, tokenToRedact: String): SendResult {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body.string()
                val parsed = runCatching {
                    json.decodeFromString<TelegramApiResponse>(rawBody)
                }.getOrNull()

                if (response.isSuccessful && parsed?.ok == true) {
                    return SendResult.Success
                }

                val code = parsed?.errorCode ?: response.code
                val description = sanitize(parsed?.description ?: response.message, tokenToRedact)
                    .ifBlank { "HTTP $code" }

                when {
                    code == 413 -> SendResult.PermanentError(
                        message = "Ukuran file melebihi batas unggahan Telegram Bot API (50 MB).",
                        httpCode = code,
                    )
                    code == 429 || code in 500..599 -> SendResult.RetryableError(
                        message = description,
                        httpCode = code,
                    )
                    code in 400..499 -> SendResult.PermanentError(
                        message = description,
                        httpCode = code,
                    )
                    else -> SendResult.RetryableError(
                        message = description,
                        httpCode = code,
                    )
                }
            }
        } catch (e: IOException) {
            SendResult.RetryableError(
                message = sanitize(e.message ?: "Gangguan jaringan", tokenToRedact),
            )
        } catch (e: Exception) {
            SendResult.PermanentError(
                message = sanitize(e.message ?: "Kesalahan tidak terduga", tokenToRedact),
            )
        }
    }

    private fun sanitize(text: String?, token: String): String {
        if (text.isNullOrBlank()) return ""
        return if (token.isNotBlank()) {
            text.replace(token, "[REDACTED]")
                .replace("bot$token", "bot[REDACTED]")
        } else {
            text
        }
    }

    @Serializable
    private data class SendMessageRequest(
        @SerialName("chat_id") val chatId: String,
        val text: String,
    )

    @Serializable
    private data class TelegramApiResponse(
        val ok: Boolean = false,
        @SerialName("error_code") val errorCode: Int? = null,
        val description: String? = null,
    )

    companion object {
        const val TELEGRAM_MAX_UPLOAD_BYTES: Long = 50L * 1024L * 1024L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OCTET_STREAM_MEDIA_TYPE = "application/octet-stream".toMediaType()
    }
}
