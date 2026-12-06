package com.campushangout.server.profile.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.profile.dto.UserProfileResponse
import com.campushangout.server.profile.service.ProfilePhotoService
import org.springframework.core.io.FileSystemResource
import org.springframework.core.io.Resource
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import java.time.Duration

@RestController
@RequestMapping("/api/v1/users")
class ProfilePhotoController(
    private val photos: ProfilePhotoService,
) {

    /** Replaces my photo (JPG or PNG, up to 5 MB). Answers with my profile, like PATCH. */
    @PostMapping("/me/profile/photo", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun upload(
        @RequestPart("file") file: MultipartFile,
        @CurrentUser user: AuthUser,
    ): ResponseEntity<ApiResponse<UserProfileResponse>> =
        ResponseEntity.ok(ApiResponse.ok(photos.upload(user.userId, file)))

    @DeleteMapping("/me/profile/photo")
    fun remove(@CurrentUser user: AuthUser): ResponseEntity<ApiResponse<UserProfileResponse>> =
        ResponseEntity.ok(ApiResponse.ok(photos.remove(user.userId)))

    /** The image itself, for signed-in approved users. The URL changes with each upload, so it caches well. */
    @GetMapping("/{userId}/photo")
    fun photo(@PathVariable userId: Long): ResponseEntity<Resource> {
        val photo = photos.photo(userId)
        return ResponseEntity.ok()
            .contentType(photo.mediaType)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(CACHE_DAYS)).cachePrivate())
            .body(FileSystemResource(photo.path))
    }

    private companion object {
        const val CACHE_DAYS = 30L
    }
}
