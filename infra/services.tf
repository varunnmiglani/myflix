# IAM Roles
resource "aws_iam_role" "ecs_task_execution_role" {
  name = "${var.app_name}-execution-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Action = "sts:AssumeRole"
      Effect = "Allow"
      Principal = {
        Service = "ecs-tasks.amazonaws.com"
      }
    }]
  })
}

resource "aws_iam_role_policy_attachment" "ecs_task_execution_role_policy" {
  role       = aws_iam_role.ecs_task_execution_role.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

# Task Role (For App to access S3)
resource "aws_iam_role" "ecs_task_role" {
  name = "${var.app_name}-task-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Action = "sts:AssumeRole"
      Effect = "Allow"
      Principal = {
        Service = "ecs-tasks.amazonaws.com"
      }
    }]
  })
}

# Allow App to access S3 Bucket
resource "aws_iam_role_policy" "app_s3_policy" {
  name = "app_s3_policy"
  role = aws_iam_role.ecs_task_role.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow"
        Action = ["s3:PutObject", "s3:GetObject", "s3:ListBucket"]
        Resource = [
          aws_s3_bucket.video_bucket.arn,
          "${aws_s3_bucket.video_bucket.arn}/*"
        ]
      }
    ]
  })
}


# --- DB Service (Singleton) ---
resource "aws_service_discovery_service" "db" {
  name = "db"
  dns_config {
    namespace_id = aws_service_discovery_private_dns_namespace.main.id
    dns_records {
      ttl  = 10
      type = "A"
    }
  }
}

resource "aws_ecs_task_definition" "db" {
  family                   = "myflix-db"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = "1024"
  memory                   = "2048"

  container_definitions = jsonencode([{
    name      = "db"
    image     = "postgres:15"
    essential = true
    environment = [
      { name = "POSTGRES_DB", value = "myflix" },
      { name = "POSTGRES_PASSWORD", value = "postgres" }
    ]
    portMappings = [{
      containerPort = 5432
      hostPort      = 5432
    }]
  }])
}

resource "aws_ecs_service" "db" {
  name            = "myflix-db-service"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.db.arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id] # Using public subnets for simplicity in this prototype to pull images
    security_groups  = [aws_security_group.ecs_db.id]
    assign_public_ip = true
  }

  service_registries {
    registry_arn = aws_service_discovery_service.db.arn
  }
}

# --- App Service (Scalable) ---
resource "aws_ecs_task_definition" "app" {
  family                   = "myflix-app"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = "4096"
  memory                   = "8192"
  execution_role_arn       = aws_iam_role.ecs_task_execution_role.arn
  task_role_arn            = aws_iam_role.ecs_task_role.arn

  container_definitions = jsonencode([{
    name      = "app"
    image     = "${aws_ecr_repository.app.repository_url}:v-custom-policy"
    essential = true
    environment = [
      { name = "SPRING_PROFILES_ACTIVE", value = "uat" },
      { name = "JAVA_TOOL_OPTIONS", value = "-XX:MaxRAMPercentage=75.0" },
      { name = "SPRING_DATASOURCE_URL", value = "jdbc:postgresql://db.myflix.local:5432/myflix" },
      { name = "SPRING_DATASOURCE_USERNAME", value = "postgres" },
      { name = "SPRING_DATASOURCE_PASSWORD", value = "postgres" },
      { name = "AWS_S3_BUCKET", value = aws_s3_bucket.video_bucket.bucket },
      { name = "CLOUDFRONT_DOMAIN", value = aws_cloudfront_distribution.s3_distribution.domain_name },
      { name = "CLOUDFRONT_KEY_PAIR_ID", value = aws_cloudfront_public_key.myflix_key.id },
      { name = "CLOUDFRONT_PRIVATE_KEY", value = base64encode(tls_private_key.cloudfront_signer.private_key_pem) }, # Passing key via ENV (Base64 encoded to preserve newlines)
      { name = "SPRING_SERVLET_MULTIPART_MAX_FILE_SIZE", value = "5GB" },
      { name = "SPRING_SERVLET_MULTIPART_MAX_REQUEST_SIZE", value = "5GB" }
    ]
    portMappings = [{
      containerPort = 8080
      hostPort      = 8080
    }]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        "awslogs-group"         = "/ecs/myflix-app"
        "awslogs-region"        = "ap-south-1"
        "awslogs-stream-prefix" = "ecs"
      }
    }
  }])
}

resource "aws_ecs_service" "app" {
  name            = "myflix-app-service"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.app.arn
  desired_count   = 1 # Scale this for more instances
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = [aws_subnet.public_1.id, aws_subnet.public_2.id]
    security_groups  = [aws_security_group.ecs_app.id]
    assign_public_ip = true
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.app.arn
    container_name   = "app"
    container_port   = 8080
  }

  depends_on = [aws_lb_listener.front_end]
}

resource "aws_cloudwatch_log_group" "app_logs" {
  name              = "/ecs/myflix-app"
  retention_in_days = 7
}
