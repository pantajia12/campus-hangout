package com.campushangout.server.storage

import org.springframework.core.io.Resource
import org.springframework.web.multipart.MultipartFile

interface FileStorage {
    fun save(file: MultipartFile): String

    fun load(key: String): Resource
}
