package com.campushangout.android.data.push

import com.campushangout.android.core.model.DeviceTokenBody
import com.campushangout.android.core.network.ApiEnvelope
import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.HTTP
import retrofit2.http.PUT

/** Push tokens (docs/api/social.md, section 9). */
interface DeviceApi {
    @PUT("api/v1/me/devices")
    suspend fun register(@Body body: DeviceTokenBody): Response<ApiEnvelope<JsonElement>>

    @HTTP(method = "DELETE", path = "api/v1/me/devices", hasBody = true)
    suspend fun unregister(@Body body: DeviceTokenBody): Response<ApiEnvelope<JsonElement>>
}
