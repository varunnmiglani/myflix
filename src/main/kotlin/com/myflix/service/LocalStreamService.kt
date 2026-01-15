package com.myflix.service

import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service
import java.util.UUID

@Service
@Profile("local")
class LocalStreamService : StreamService {

    override fun getPlayInfo(videoId: UUID, response: HttpServletResponse): Map<String, String> {
        // Localhost URL
        return mapOf(
            "url" to "http://localhost:8080/content/$videoId/index.m3u8"
        )
    }
}
