package com.campushangout.server.profile.storage

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import java.util.UUID

/**
 * Profile photos on the server's disk, apart from student ID images (those are private to admins;
 * these are shown to other students). File names are random, so a URL cannot be guessed from a user id.
 */
@Component
class ProfilePhotoStorage(
    @Value("\${profile.photo-directory:uploads/profile-photos}")
    directory: String,
) {
    private val root: Path = Paths.get(directory).toAbsolutePath().normalize()

    /** Saves the bytes under a new name and returns that name (the key). */
    fun save(bytes: ByteArray, extension: String): String {
        Files.createDirectories(root)
        val key = "${UUID.randomUUID()}.$extension"
        Files.write(root.resolve(key), bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
        return key
    }

    /** The file for [key], or null when the key is malformed or the file is gone. */
    fun find(key: String): Path? {
        if (!KEY_PATTERN.matches(key)) return null
        val path = root.resolve(key).normalize()
        if (!path.startsWith(root) || Files.isSymbolicLink(path) || !Files.isRegularFile(path)) return null
        return path
    }

    fun delete(key: String?) {
        if (key == null) return
        find(key)?.let { Files.deleteIfExists(it) }
    }

    private companion object {
        val KEY_PATTERN = Regex("^[0-9a-f-]{36}\\.(jpg|png)$")
    }
}
