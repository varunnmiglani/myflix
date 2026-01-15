package com.myflix.service

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.name

@Service
@Profile("uat", "prod")
class S3StorageService(
    private val s3Client: S3Client
) : StorageService {

    @Value("\${aws.s3.bucket}")
    lateinit var bucketName: String

    private val logger = LoggerFactory.getLogger(S3StorageService::class.java)

    override fun store(file: MultipartFile, id: UUID): String {
        val key = "$id/${file.originalFilename}"
        
        logger.info("Uploading to S3: $bucketName/$key")
        
        val request = PutObjectRequest.builder()
            .bucket(bucketName)
            .key(key)
            .build()
            
        s3Client.putObject(request, RequestBody.fromInputStream(file.inputStream, file.size))
        
        return key
    }

    override fun getVideoDirectory(id: UUID): Path? {
        return null // No local directory for S3
    }

    override fun downloadToLocal(key: String, destination: Path) {
        logger.info("Downloading from S3: $bucketName/$key")
        val request = software.amazon.awssdk.services.s3.model.GetObjectRequest.builder()
            .bucket(bucketName)
            .key(key)
            .build()
            
        s3Client.getObject(request, destination)
    }

    override fun uploadDirectory(localDir: Path, prefix: String) {
        Files.walk(localDir).use { paths ->
            paths.filter { Files.isRegularFile(it) }.forEach { file ->
                val relativePath = localDir.relativize(file)
                val key = "$prefix/${relativePath}"
                
                logger.info("Uploading segment to S3: $key")
                
                val request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build()
                    
                s3Client.putObject(request, RequestBody.fromFile(file))
            }
        }
    }
}
