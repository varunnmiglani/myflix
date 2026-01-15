package com.myflix.service

import java.nio.file.Files
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Service
import software.amazon.awssdk.services.cloudfront.CloudFrontUtilities
import software.amazon.awssdk.services.cloudfront.cookie.CookiesForCannedPolicy
import software.amazon.awssdk.services.cloudfront.model.CannedSignerRequest

@Service
@Profile("uat", "prod")
class CloudFrontCookieService {

    @Value("\${cloudfront.domain}") lateinit var domain: String

    @Value("\${cloudfront.key-pair-id}") lateinit var keyPairId: String

    @Value("\${cloudfront.private-key}") lateinit var privateKeyContent: String

    private val logger = LoggerFactory.getLogger(CloudFrontCookieService::class.java)

    fun createSignedCookies(resourcePath: String): Map<String, String> {
        try {
            val cloudFrontUtilities = CloudFrontUtilities.create()
            val expirationDate = Instant.now().plus(1, ChronoUnit.HOURS)

            // ... (key setup logic same) ...

            // Reconstruct the PEM format properly
            val cleanKey =
                    privateKeyContent
                            .replace("-----BEGIN PRIVATE KEY-----", "")
                            .replace("-----END PRIVATE KEY-----", "")
                            .replace("\\n", "")
                            .replace("\n", "")
                            .trim()

            val keyPath = Files.createTempFile("cf-key", ".pem")
            val pemContent = "-----BEGIN PRIVATE KEY-----\n$cleanKey\n-----END PRIVATE KEY-----"
            Files.writeString(keyPath, pemContent)

            val request =
                    CannedSignerRequest.builder()
                            .resourceUrl(resourcePath)
                            .privateKey(keyPath)
                            .keyPairId(keyPairId)
                            .expirationDate(expirationDate)
                            .build()

            val cookies: CookiesForCannedPolicy =
                    cloudFrontUtilities.getCookiesForCannedPolicy(request)

            return mapOf(
                    "CloudFront-Policy" to cookies.expiresHeaderValue(),
                    "CloudFront-Signature" to cookies.signatureHeaderValue(),
                    "CloudFront-Key-Pair-Id" to cookies.keyPairIdHeaderValue()
            )
        } catch (e: Exception) {
            logger.error("Error signing cookies", e)
            return emptyMap()
        }
    }

    fun createSignedUrl(resourceUrl: String): String {
        try {
            val cloudFrontUtilities = CloudFrontUtilities.create()
            val expirationDate = Instant.now().plus(1, ChronoUnit.HOURS)

            // Base64 decode the key because it was encoded in Terraform to preserve format through
            // Env Vars
            val decodedBytes = java.util.Base64.getDecoder().decode(privateKeyContent)
            val correctAndCleanKey = String(decodedBytes, java.nio.charset.StandardCharsets.UTF_8)

            val keyPath = Files.createTempFile("cf-key", ".pem")
            Files.writeString(keyPath, correctAndCleanKey)

            // Use Custom Policy with wildcard to allow access to all segments (.ts)
            val wildcardResourcePath = resourceUrl.substringBeforeLast("/") + "/*"

            val request =
                    software.amazon.awssdk.services.cloudfront.model.CustomSignerRequest.builder()
                            .resourceUrl(wildcardResourcePath)
                            .privateKey(keyPath)
                            .keyPairId(keyPairId)
                            .expirationDate(expirationDate)
                            .build()

            val signedUrlObj = cloudFrontUtilities.getSignedUrlWithCustomPolicy(request)
            val signedWildcardUrl = signedUrlObj.url()

            // Extract the query parameters (Signature, Policy, Key-Pair-Id)
            val queryParams = signedWildcardUrl.substringAfter("?")

            // Return the original URL with the wildcard parameters appended
            return "$resourceUrl?$queryParams"
        } catch (e: Exception) {
            logger.error("Error signing url", e)
            return resourceUrl
        }
    }
}
