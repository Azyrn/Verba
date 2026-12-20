package com.skeler.verba.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Streaming

/**
 * Verba's translation Worker (worker/src/index.ts). The app sends only the
 * text and language names; the Worker owns the model, prompt and key.
 */
interface TranslateApi {

    @Streaming
    @Headers("Accept: text/event-stream")
    @POST(".")
    fun translate(@Body request: TranslateRequest): Call<ResponseBody>
}

@Serializable
data class TranslateRequest(
    val text: String,
    /** English name of the source language, or null to auto-detect. */
    val source: String?,
    val target: String,
)

@Serializable
data class TranslateResponse(
    val translation: String? = null,
)

/** Read Fireworks data-only SSE events. A dropped connection must never save a partial answer. */
internal fun ResponseBody.readTranslation(json: Json, onPartial: (String) -> Unit): String {
    // An older Worker still returns JSON during rollout.
    if (contentType()?.subtype == "json") {
        return json.decodeFromString<TranslateResponse>(string()).translation.orEmpty().trim()
    }
    val text = StringBuilder()
    val source = source()
    while (true) {
        val line = source.readUtf8Line() ?: throw java.io.EOFException("Incomplete translation")
        if (!line.startsWith("data:")) continue
        val data = line.substringAfter(':').trim()
        if (data == "[DONE]") return text.toString().trim()
        if (data.isEmpty()) continue
        val chunk = json.parseToJsonElement(data).jsonObject
        check("error" !in chunk)
        val delta = chunk["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("delta")?.jsonObject ?: continue
        val content = delta["content"]?.jsonPrimitive?.contentOrNull ?: continue
        if (content.isEmpty()) continue
        text.append(content)
        if (text.isNotBlank()) onPartial(text.toString().trimStart())
    }
}
