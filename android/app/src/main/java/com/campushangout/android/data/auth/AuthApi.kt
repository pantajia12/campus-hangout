package com.campushangout.android.data.auth

import com.campushangout.android.core.model.CreateProfileBody
import com.campushangout.android.core.model.Credentials
import com.campushangout.android.core.model.DeleteAccountBody
import com.campushangout.android.core.model.LoginResult
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.Option
import com.campushangout.android.core.model.PatchProfileBody
import com.campushangout.android.core.model.SignupBody
import com.campushangout.android.core.model.SignupResult
import com.campushangout.android.core.model.StudentVerification
import com.campushangout.android.core.network.ApiEnvelope
import kotlinx.serialization.json.JsonElement
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part

/** Account endpoints. When they move to /api/v1 (account issue #1), only these paths change. */
interface AuthApi {

    @POST("api/v1/auth/signup")
    suspend fun signup(@Body body: SignupBody): Response<ApiEnvelope<SignupResult>>

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: Credentials): Response<ApiEnvelope<LoginResult>>

    @GET("api/v1/users/me")
    suspend fun me(): Response<ApiEnvelope<Me>>

    @POST("api/v1/users/me/profile")
    suspend fun createProfile(@Body body: CreateProfileBody): Response<ApiEnvelope<Me>>

    @PATCH("api/v1/users/me/profile")
    suspend fun patchProfile(@Body body: PatchProfileBody): Response<ApiEnvelope<Me>>

    @Multipart
    @POST("api/v1/users/me/profile/photo")
    suspend fun uploadPhoto(@Part file: MultipartBody.Part): Response<ApiEnvelope<Me>>

    @DELETE("api/v1/users/me/profile/photo")
    suspend fun removePhoto(): Response<ApiEnvelope<Me>>

    /** Deletes the account and everything in it. The password is checked again. */
    @HTTP(method = "DELETE", path = "api/v1/users/me", hasBody = true)
    suspend fun deleteAccount(@Body body: DeleteAccountBody): Response<ApiEnvelope<JsonElement>>

    @GET("api/v1/languages")
    suspend fun languages(): Response<ApiEnvelope<List<Option>>>

    @GET("api/v1/interests")
    suspend fun interests(): Response<ApiEnvelope<List<Option>>>

    @Multipart
    @POST("api/v1/student-verifications")
    suspend fun submitStudentId(@Part file: MultipartBody.Part): Response<ApiEnvelope<StudentVerification>>

    @GET("api/v1/student-verifications/me")
    suspend fun studentIdStatus(): Response<ApiEnvelope<StudentVerification>>
}
