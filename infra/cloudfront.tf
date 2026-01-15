resource "aws_s3_bucket" "video_bucket" {
  bucket_prefix = "${var.app_name}-videos-"
  force_destroy = true

  cors_rule {
    allowed_headers = ["*"]
    allowed_methods = ["GET", "HEAD"]
    allowed_origins = ["*"]
    expose_headers  = []
    max_age_seconds = 3000
  }
}

# OAC - Origin Access Control
resource "aws_cloudfront_origin_access_control" "myflix_oac" {
  name                              = "myflix-oac"
  description                       = "OAC for MyFlix S3"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}

# CloudFront Public Key for Signed Cookies
# IMPORTANT: In a real "infra-as-code" setup, you'd generate this key pair outside 
# or use a pre-existing one. For simplicity in this script, we will generate a key pair.
# However, terraform 'tls_private_key' stores the private key in state (insecure).
# For this prototype, we'll accept it, but note it as a security trade-off.

resource "tls_private_key" "cloudfront_signer" {
  algorithm = "RSA"
  rsa_bits  = 2048
}

resource "aws_cloudfront_public_key" "myflix_key" {
  comment     = "MyFlix Signing Key"
  encoded_key = tls_private_key.cloudfront_signer.public_key_pem
  name_prefix = "myflix-key-"
}

resource "aws_cloudfront_key_group" "myflix_key_group" {
  comment = "MyFlix Key Group"
  items   = [aws_cloudfront_public_key.myflix_key.id]
  name    = "myflix-key-group"
}

resource "aws_cloudfront_distribution" "s3_distribution" {
  origin {
    domain_name              = aws_s3_bucket.video_bucket.bucket_regional_domain_name
    origin_access_control_id = aws_cloudfront_origin_access_control.myflix_oac.id
    origin_id                = "S3Origin"
  }

  enabled = true

  default_cache_behavior {
    allowed_methods  = ["GET", "HEAD"]
    cached_methods   = ["GET", "HEAD"]
    target_origin_id = "S3Origin"

    # AWS Managed Policy: Managed-CORS-with-preflight-and-SecurityHeadersPolicy
    response_headers_policy_id = "eaab4381-ed33-4a86-88ca-d9558dc6cd63"

    forwarded_values {
      query_string = false
      cookies {
        forward = "none" # CloudFront handles the signed cookies itself
      }
    }

    viewer_protocol_policy = "redirect-to-https"
    min_ttl                = 0
    default_ttl            = 3600
    max_ttl                = 86400

    # Restrict Viewer Access (Signed Cookies/URLs)
    trusted_key_groups = [aws_cloudfront_key_group.myflix_key_group.id]
  }

  restrictions {
    geo_restriction {
      restriction_type = "none"
    }
  }

  viewer_certificate {
    cloudfront_default_certificate = true
  }
}

# IAM Policy for S3 to allow CloudFront
resource "aws_s3_bucket_policy" "allow_cloudfront" {
  bucket = aws_s3_bucket.video_bucket.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "AllowCloudFrontServicePrincipal"
        Effect = "Allow"
        Principal = {
          Service = "cloudfront.amazonaws.com"
        }
        Action   = "s3:GetObject"
        Resource = "${aws_s3_bucket.video_bucket.arn}/*"
        Condition = {
          StringEquals = {
            "AWS:SourceArn" = aws_cloudfront_distribution.s3_distribution.arn
          }
        }
      }
    ]
  })
}
