package com.myflix.service

import java.security.KeyPairGenerator
import java.util.Base64
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class CloudFrontCookieServiceTest {

    @Test
    fun `should decode base64 key and create signed url`() {
        // 1. Generate a real RSA Private Key (PKCS#8 format is default in Java)
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val kp = kpg.generateKeyPair()
        val privateKey = kp.private

        // Convert to PEM format string
        val encoder = Base64.getMimeEncoder(64, byteArrayOf(10)) // CRLF line endings
        val pemKey =
                "-----BEGIN PRIVATE KEY-----\n" +
                        encoder.encodeToString(privateKey.encoded) +
                        "\n-----END PRIVATE KEY-----"

        // 2. Simulate Terraform's Base64 encoding of that PEM
        val encodedKeyForEnv = Base64.getEncoder().encodeToString(pemKey.toByteArray())

        // 3. Setup Service
        val service = CloudFrontCookieService()

        // Inject values using Reflection or a helper since they are @Value fields
        setField(service, "privateKeyContent", encodedKeyForEnv)
        setField(service, "keyPairId", "TEST_KEY_PAIR_ID")
        setField(service, "domain", "test.cloudfront.net")

        // 4. Test
        val url = service.createSignedUrl("https://test.cloudfront.net/video.mp4")

        println("Generated URL: $url")
        assertNotNull(url)
        assert(url.contains("Policy="))
        assert(url.contains("Signature="))
        assert(url.contains("Key-Pair-Id=TEST_KEY_PAIR_ID"))
    }

    private fun setField(target: Any, fieldName: String, value: Any) {
        val field = target.javaClass.getDeclaredField(fieldName)
        field.isAccessible = true
        field.set(target, value)
    }
}
