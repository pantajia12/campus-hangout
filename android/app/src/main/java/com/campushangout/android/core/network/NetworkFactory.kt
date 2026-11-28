package com.campushangout.android.core.network

import com.campushangout.android.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** Builds the HTTP stack. Kept free of Android UI code so it can be reused and tested. */
object NetworkFactory {

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    /** Requests are written against this placeholder; [BaseUrlInterceptor] swaps in the real server. */
    private const val PLACEHOLDER_BASE_URL = "http://localhost/"

    fun okHttpClient(
        serverConfig: ServerConfig,
        tokenProvider: () -> String?,
        onUnauthorized: () -> Unit,
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(BaseUrlInterceptor(serverConfig))
            .addInterceptor(AuthInterceptor(tokenProvider, onUnauthorized))
        if (BuildConfig.DEBUG) {
            builder.addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
        }
        return builder.build()
    }

    fun retrofit(client: OkHttpClient): Retrofit =
        Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
}

/** Sends every request to the server currently chosen in [ServerConfig]. */
class BaseUrlInterceptor(private val serverConfig: ServerConfig) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val target = serverConfig.baseUrl
        val original = chain.request()
        val url = original.url.newBuilder()
            .scheme(target.scheme)
            .host(target.host)
            .port(target.port)
            .build()
        return chain.proceed(original.newBuilder().url(url).build())
    }
}

/** Adds the access token, and reports a rejected token (401) so the app can show the login screen. */
class AuthInterceptor(
    private val tokenProvider: () -> String?,
    private val onUnauthorized: () -> Unit,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider()
        val original = chain.request()
        val request = if (token != null && original.header("Authorization") == null) {
            original.newBuilder().header("Authorization", "Bearer $token").build()
        } else {
            original
        }
        val response = chain.proceed(request)
        if (response.code == 401 && token != null) {
            onUnauthorized()
        }
        return response
    }
}
