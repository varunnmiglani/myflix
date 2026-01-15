package com.myflix.service

import org.springframework.web.multipart.MultipartFile
import java.nio.file.Path
import java.util.UUID

interface StorageService {
    fun store(file: MultipartFile, id: UUID): String // Returns path or key
    fun getVideoDirectory(id: UUID): Path? // Returns local path if applicable, null if cloud
    fun downloadToLocal(key: String, destination: Path) // Helper for transcoding
    fun uploadDirectory(localDir: Path, prefix: String) // Helper for uploading HLS segments
}
