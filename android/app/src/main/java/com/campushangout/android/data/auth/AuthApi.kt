package com.campushangout.android.data.auth

import com.campushangout.android.core.model.CreateProfileBody
import com.campushangout.android.core.model.Credentials
import com.campushangout.android.core.model.LoginResult
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.Option
import com.campushangout.android.core.model.PatchProfileBody
import com.campushangout.android.core.model.SignupResult
import com.campushangout.android.core.model.StudentVerification
import com.campushangout.android.core.network.ApiEnvelope
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part

/** Account endpoints. When they move to /api/v1 (account issue #1), only these paths change. */
interface AuthApi {

    @POST("api/auth/signup")
    suspend fun signup(@Body body: Credentials): Response<ApiEnvelope<SignupResult>>

    @POST("api/auth/login")
    suspend fun login(@Body body: Credentials): Response<ApiEnvelope<LoginResult>>

    @GET("api/users/me")
    suspend fun me(): Response<ApiEnvelope<Me>>

    @POST("api/users/me/profile")
    suspend fun createProfile(@Body body: CreateProfileBody): Response<ApiEnvelope<Me>>

    @PATCH("api/users/me/profile")
    suspend fun patchProfile(@Body body: PatchProfileBody): Response<ApiEnvelope<Me>>

    @GET("api/languages")
    suspend fun languages(): Response<ApiEnvelope<List<Option>>>

    @GET("api/interests")
    suspend fun interests(): Response<ApiEnvelope<List<Option>>>

    @Multipart
    @POST("api/student-verifications")
    suspend fun submitStudentId(@Part file: MultipartBody.Part): Response<ApiEnvelope<StudentVerification>>

    @GET("api/student-verifications/me")
    suspend fun studentIdStatus(): Response<ApiEnvelope<StudentVerification>>
}
