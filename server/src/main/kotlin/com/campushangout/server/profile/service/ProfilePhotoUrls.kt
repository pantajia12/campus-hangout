package com.campushangout.server.profile.service

/**
 * The photo URL other people's apps load. The key part changes with every upload, so the app can cache
 * a photo forever and still gets the new one after a change.
 */
object ProfilePhotoUrls {
    fun of(userId: Long, photoKey: String?): String? =
        photoKey?.let { "/api/v1/users/$userId/photo?v=${it.take(VERSION_LENGTH)}" }

    private const val VERSION_LENGTH = 8
}
