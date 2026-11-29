package com.campushangout.android.data.auth

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.campushangout.android.core.model.CreateProfileBody
import com.campushangout.android.core.model.Credentials
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.Option
import com.campushangout.android.core.model.PatchProfileBody
import com.campushangout.android.core.model.SignupResult
import com.campushangout.android.core.model.StudentVerification
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import com.campushangout.android.core.network.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import kotlin.math.max

class AuthRepository(
    private val api: AuthApi,
    private val json: Json,
    private val contentResolver: ContentResolver,
) {

    suspend fun signup(email: String, password: String): ApiResult<SignupResult> =
        apiCall(json) { api.signup(Credentials(email, password)) }

    /** Returns the access token. */
    suspend fun login(email: String, password: String): ApiResult<String> =
        apiCall(json) { api.login(Credentials(email, password)) }.map { it.accessToken }

    suspend fun me(): ApiResult<Me> = apiCall(json) { api.me() }

    suspend fun languages(): ApiResult<List<Option>> = apiCall(json) { api.languages() }

    suspend fun interests(): ApiResult<List<Option>> = apiCall(json) { api.interests() }

    suspend fun createProfile(body: CreateProfileBody): ApiResult<Me> =
        apiCall(json) { api.createProfile(body) }

    suspend fun patchProfile(body: PatchProfileBody): ApiResult<Me> = apiCall(json) { api.patchProfile(body) }

    suspend fun studentIdStatus(): ApiResult<StudentVerification> = apiCall(json) { api.studentIdStatus() }

    /**
     * Uploads the chosen photo. It is converted to a JPEG of at most [MAX_SIDE] pixels first, so any
     * photo the phone can open (HEIC, WebP, huge camera files) is accepted by the server.
     */
    suspend fun submitStudentId(photo: Uri): ApiResult<StudentVerification> {
        val jpeg = withContext(Dispatchers.IO) { runCatching { toJpeg(photo) }.getOrNull() }
            ?: return ApiResult.Failure("IMAGE_UNREADABLE", null, -1)
        val part = MultipartBody.Part.createFormData(
            "file",
            "student-id.jpg",
            jpeg.toRequestBody("image/jpeg".toMediaType()),
        )
        return apiCall(json) { api.submitStudentId(part) }
    }

    private fun toJpeg(uri: Uri): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not an image" }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Cannot decode image")

        val longest = max(decoded.width, decoded.height)
        val bitmap = if (longest > MAX_SIDE) {
            val scale = MAX_SIDE.toFloat() / longest
            Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
        } else {
            decoded
        }
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }

    private companion object {
        const val MAX_SIDE = 1600
        const val JPEG_QUALITY = 85
    }
}
