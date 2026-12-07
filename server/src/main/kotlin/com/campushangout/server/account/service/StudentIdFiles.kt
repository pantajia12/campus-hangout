package com.campushangout.server.account.service

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.nio.file.Files
import java.nio.file.Paths

/** Deletes student ID images from the storage folder when their account is deleted. */
@Component
class StudentIdFiles(
    @Value("\${student-verification.storage-directory:uploads/student-ids}")
    directory: String,
) {
    private val root = Paths.get(directory).toAbsolutePath().normalize()

    fun delete(key: String) {
        // Same file names as the storage writes (random UUID and extension); anything else is left alone.
        if (!KEY_PATTERN.matches(key)) return
        val path = root.resolve(key).normalize()
        if (!path.startsWith(root) || Files.isSymbolicLink(path)) return
        Files.deleteIfExists(path)
    }

    private companion object {
        val KEY_PATTERN = Regex("^[0-9a-fA-F-]{36}\\.(jpg|png)$")
    }
}
