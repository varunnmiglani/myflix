package com.myflix.service

import jakarta.servlet.http.HttpServletResponse
import java.util.UUID

interface StreamService {
    fun getPlayInfo(videoId: UUID, response: HttpServletResponse): Map<String, String>
}
