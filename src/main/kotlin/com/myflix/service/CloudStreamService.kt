package com.myflix.service

import jakarta.servlet.http.HttpServletResponse
import java.util.UUID
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service

@Service
@Profile("uat", "prod")
class CloudStreamService(private val cloudFrontCookieService: CloudFrontCookieService) :
        StreamService {

    @Value("\${cloudfront.domain}") lateinit var cloudfrontDomain: String

    override fun getPlayInfo(videoId: UUID, response: HttpServletResponse): Map<String, String> {
        val resourcePath = "https://$cloudfrontDomain/$videoId/index.m3u8"

        // Generate Signed URL (Cookies don't work cross-domain without custom CNAME)
        val signedUrl = cloudFrontCookieService.createSignedUrl(resourcePath)

        return mapOf("url" to signedUrl)
    }
}
