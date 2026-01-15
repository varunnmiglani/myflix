package com.myflix.service

import com.myflix.model.ProcessingStatus
import com.myflix.model.Video
import com.myflix.repository.VideoRepository
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.io.path.createDirectories

@Service
class VideoService(
    private val videoRepository: VideoRepository,
    private val storageService: StorageService,
    private val transcodingService: TranscodingService
) {

    fun getVideo(id: UUID): Video = videoRepository.findById(id).orElseThrow()
    
    fun getAllVideos(): List<Video> = videoRepository.findAll()

    fun uploadVideo(file: MultipartFile, title: String): Video {
        var video = Video(
            title = title,
            filePath = "", 
            status = ProcessingStatus.PENDING
        )
        video = videoRepository.save(video)

        // Store file (Returns absolute path locally, or S3 Key remotely)
        val savedPath = storageService.store(file, video.id!!)
        video = video.copy(filePath = savedPath)
        videoRepository.save(video)

        // Trigger Async Processing
        processVideo(video.id!!)

        return video
    }

    @Async
    fun processVideo(videoId: UUID) {
        val video = videoRepository.findById(videoId).orElseThrow()
        try {
            updateStatus(video, ProcessingStatus.PROCESSING)
            
            // Determine working directory
            // If local, we can work directly in the storage dir (maybe)
            // If cloud, we MUST work in a temp dir
            
            // Unified approach: Always work in a temp dir for transcoding to keep it clean, 
            // then move/upload result. 
            // BUT for local optimization, we can keep the old way? 
            // Let's stick to the interface methods.
            
            val tempDir = Files.createTempDirectory("myflix-$videoId")
            val tempSource = tempDir.resolve("input.mp4")
            val tempOutput = tempDir.resolve("hls")
            tempOutput.createDirectories()

            // 1. Get Source File
            // If local, filePath is absolute path. 
            // If cloud, filePath is Key.
            storageService.downloadToLocal(video.filePath, tempSource)

            // 2. Transcode
            transcodingService.transcodeToHls(tempSource, tempOutput)

            // 3. Store Result
            // Local: move files to final dir
            // Cloud: upload files to S3
            // implementation detail hidden in uploadDirectory
            
            // For local optimize: 
            // storageService.getVideoDirectory(videoId) returns non-null > uses that
            // If null > uploadDirectory uses S3
            
            val localTargetDir = storageService.getVideoDirectory(videoId)
            
            if (localTargetDir != null) {
                // Local Profile
                // Move hls files to specific directory
                Files.walk(tempOutput).forEach { source ->
                    if (Files.isRegularFile(source)) {
                        val relative = tempOutput.relativize(source)
                        val target = localTargetDir.resolve(relative)
                        Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                    }
                }
            } else {
                // Cloud Profile
                storageService.uploadDirectory(tempOutput, videoId.toString())
            }

            // Cleanup
            try {
                Files.walk(tempDir)
                    .sorted(java.util.Comparator.reverseOrder())
                    .map { it.toFile() }
                    .forEach { it.delete() }
            } catch (e: Exception) {
               // ignore cleanup errors
            }

            val updatedVideo = video.copy(
                hlsPath = "index.m3u8", // Relative path
                status = ProcessingStatus.COMPLETED
            )
            videoRepository.save(updatedVideo)
            
        } catch (e: Exception) {
            e.printStackTrace()
            updateStatus(video, ProcessingStatus.FAILED)
        }
    }

    private fun updateStatus(video: Video, status: ProcessingStatus) {
        val updated = video.copy(status = status)
        videoRepository.save(updated)
    }
}
