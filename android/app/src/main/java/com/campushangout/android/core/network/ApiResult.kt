package com.campushangout.android.core.network

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** The server's response envelope (docs/api/conventions.md). */
@Serializable
data class ApiEnvelope<T>(
    val success: Boolean = false,
    val data: T? = null,
    val error: ApiErrorBody? = null,
)

@Serializable
data class ApiErrorBody(
    val code: String = "UNKNOWN",
    val message: String? = null,
    val details: List<ApiFieldError>? = null,
)

@Serializable
data class ApiFieldError(
    val field: String = "",
    val reason: String = "",
)

/** Result of one API call. Screens decide what to show from [Failure.code], never from the message. */
sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>

    data class Failure(
        val code: String,
        val message: String?,
        val httpStatus: Int,
        val details: List<ApiFieldError> = emptyList(),
    ) : ApiResult<Nothing>

    /** No answer from the server (offline, wrong address, server stopped). */
    data class NetworkError(val cause: Throwable) : ApiResult<Nothing>
}

inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Success -> ApiResult.Success(transform(data))
    is ApiResult.Failure -> this
    is ApiResult.NetworkError -> this
}

/** Calls an endpoint that returns data. A missing `data` counts as a failure. */
suspend fun <T> apiCall(json: Json, call: suspend () -> Response<ApiEnvelope<T>>): ApiResult<T> =
    guard {
        val response = call()
        if (response.isSuccessful) {
            val data = response.body()?.data
            if (data != null) ApiResult.Success(data) else ApiResult.Failure("EMPTY_RESPONSE", null, response.code())
        } else {
            response.toFailure(json)
        }
    }

/** Calls an endpoint whose success has no data (e.g. leave, cancel). */
suspend fun apiCallUnit(json: Json, call: suspend () -> Response<ApiEnvelope<JsonElement>>): ApiResult<Unit> =
    guard {
        val response = call()
        if (response.isSuccessful) ApiResult.Success(Unit) else response.toFailure(json)
    }

private inline fun <T> guard(block: () -> ApiResult<T>): ApiResult<T> =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        ApiResult.NetworkError(e)
    } catch (e: SerializationException) {
        ApiResult.Failure("PARSE_ERROR", e.message, -1)
    } catch (e: Exception) {
        ApiResult.Failure("CLIENT_ERROR", e.message, -1)
    }

private val errorEnvelopeSerializer: KSerializer<ApiEnvelope<JsonElement>> =
    ApiEnvelope.serializer(JsonElement.serializer())

internal fun Response<*>.toFailure(json: Json): ApiResult.Failure {
    val raw = try {
        errorBody()?.string()
    } catch (e: IOException) {
        null
    }
    val error = raw?.let { text ->
        runCatching { json.decodeFromString(errorEnvelopeSerializer, text).error }.getOrNull()
    }
    return ApiResult.Failure(
        code = error?.code ?: "HTTP_${code()}",
        message = error?.message,
        httpStatus = code(),
        details = error?.details.orEmpty(),
    )
}
