package com.myflix.controller

import com.myflix.model.Video
import com.myflix.service.StreamService
import com.myflix.service.VideoService
import jakarta.servlet.http.HttpServletResponse
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/api/videos")
class VideoController(
        private val videoService: VideoService,
        private val streamService: StreamService
) {

    @GetMapping fun listVideos(): List<Video> = videoService.getAllVideos()

    @GetMapping("/{id}") fun getVideo(@PathVariable id: UUID): Video = videoService.getVideo(id)

    @GetMapping("/{id}/play")
    fun playVideo(@PathVariable id: UUID, response: HttpServletResponse): Map<String, String> {
        return streamService.getPlayInfo(id, response)
    }

    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun uploadVideo(
            @RequestParam("file") file: MultipartFile,
            @RequestParam("title") title: String
    ): Video {
        return videoService.uploadVideo(file, title)
    }
}
