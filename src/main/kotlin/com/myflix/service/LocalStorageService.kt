package com.myflix.service

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlin.io.path.createDirectories
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile

@Service
@Profile("local")
class LocalStorageService : StorageService {

    private val rootLocation = Path.of("data")

    init {
        rootLocation.createDirectories()
    }

    override fun store(file: MultipartFile, id: UUID): String {
        val destinationDir = rootLocation.resolve(id.toString())
        destinationDir.createDirectories()
        val destinationFile = destinationDir.resolve(file.originalFilename ?: "input.mp4")

        Files.copy(file.inputStream, destinationFile, StandardCopyOption.REPLACE_EXISTING)
        return destinationFile.toAbsolutePath().toString()
    }

    override fun getVideoDirectory(id: UUID): Path {
        return rootLocation.resolve(id.toString())
    }

    override fun downloadToLocal(key: String, destination: Path) {
        // For local, 'key' is already the absolute path. verify it exists.
        val source = Path.of(key)
        Files.copy(source, destination, StandardCopyOption.REPLACE_EXISTING)
    }

    override fun uploadDirectory(localDir: Path, prefix: String) {
        // No-op for local, as TranscodingService writes directly to the target dir
    }
}
