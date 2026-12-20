package com.skeler.verba.data

import com.skeler.verba.BuildConfig
import com.skeler.verba.data.remote.TranslateApi
import com.skeler.verba.data.remote.TranslateRequest
import com.skeler.verba.data.remote.readTranslation
import com.skeler.verba.model.Language
import com.skeler.verba.model.TranslationError
import com.skeler.verba.model.VerbaModel
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface TranslationOutcome {
    data class Partial(val text: String) : TranslationOutcome
    data class Success(val text: String) : TranslationOutcome
    data class Failure(val error: TranslationError) : TranslationOutcome
}

@Singleton
class TranslationRepository @Inject constructor(
    private val api: TranslateApi,
    private val json: Json,
    private val offline: MlKitTranslator,
) {

    fun translate(
        text: String,
        source: Language,
        target: Language,
        model: VerbaModel,
    ): Flow<TranslationOutcome> = channelFlow {
        if (model.provider.onDevice) {
            send(offline.translate(text, source, target))
            return@channelFlow
        }
        if (BuildConfig.VERBA_API_URL.isBlank() || BuildConfig.VERBA_APP_TOKEN.isBlank()) {
            send(TranslationOutcome.Failure(TranslationError.NOT_CONFIGURED))
            return@channelFlow
        }

        val call = api.translate(TranslateRequest(text, source.name.takeUnless { source.isAuto }, target.name))
        launch(Dispatchers.IO) {
            val outcome = try {
                val response = call.execute()
                if (!response.isSuccessful) {
                    response.errorBody()?.close()
                    TranslationOutcome.Failure(TranslationError.fromStatus(response.code()))
                } else {
                    val result = response.body()?.use { body ->
                        body.readTranslation(json) { trySend(TranslationOutcome.Partial(it)) }
                    }.orEmpty()
                    if (result.isEmpty()) TranslationOutcome.Failure(TranslationError.EMPTY_RESPONSE)
                    else TranslationOutcome.Success(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                TranslationOutcome.Failure(TranslationError.NETWORK)
            } catch (_: Exception) {
                TranslationOutcome.Failure(TranslationError.UNKNOWN)
            }
            send(outcome)
            close()
        }
        // Cancellation must interrupt a blocking read even after headers have arrived.
        awaitClose { call.cancel() }
    }.conflate()
}
