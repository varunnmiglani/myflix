# MyFlix Infrastructure Operations Guide

This guide details how to set up your environment, deploy the MyFlix Cloud Streaming application to AWS, and manage its lifecycle.

## 🛠 Prerequisites & Setup

### 1. Install Tools
You will need the following tools installed on your local machine:

**macOS (via Homebrew):**
```bash
# Install Terraform (Infrastructure as Code)
brew tap hashicorp/tap
brew install hashicorp/tap/terraform

# Install AWS CLI (Command Line Interface)
brew install awscli

# Install Docker (Container Runtime)
brew install --cask docker
# Ensure Docker Desktop is running!
```

### 2. Configure AWS CLI
You must authenticate with AWS to allow Terraform to create resources.

1.  **Get Credentials**: Obtain your **Access Key ID** and **Secret Access Key** from the AWS IAM Console (User: `AdministratorAccess` or sufficient permissions).
2.  **Run Configuration**:
    ```bash
    aws configure
    ```
    *   **AWS Access Key ID**: `YOUR_ACCESS_KEY`
    *   **AWS Secret Access Key**: `YOUR_SECRET_KEY`
    *   **Default region name**: `ap-south-1` (or your preferred region)
    *   **Default output format**: `json`

3.  **Verify Access**:
    ```bash
    aws sts get-caller-identity
    # Should return your UserId and Account details
    ```

---

## 🚀 Deployment Workflow

We use a 2-stage deployment because the ECS Service requires the Docker image to exist in ECR *before* it can start.

### Phase 1: Infrastructure Initialization (ECR)
Create the Elastic Container Registry (ECR) repo so we have a place to push our Docker image.

```bash
cd infra
terraform init
terraform apply -target=aws_ecr_repository.app -auto-approve
```

### Phase 2: Build & Push Docker Image
Build the application and push it to the newly created ECR repository.

```bash
# 1. Login to ECR (Retrieves a temporary token)
aws ecr get-login-password --region ap-south-1 | docker login --username AWS --password-stdin <YOUR_ACCOUNT_ID>.dkr.ecr.ap-south-1.amazonaws.com

# 2. Build the Docker image (from project root)
cd ..
./gradlew bootJar   # Build the jar
docker build --platform linux/amd64 -t myflix-app:v-custom-policy .

# 3. Tag and Push
# Replace <ECR_URL> with your repo URL (e.g., 123456789.dkr.ecr.ap-south-1.amazonaws.com/myflix-app)
docker tag myflix-app:v-custom-policy <ECR_URL>:v-custom-policy
docker push <ECR_URL>:v-custom-policy
```
> **Note**: We use specific tags (e.g., `v-custom-policy`) instead of `latest` to ensure ECS picks up code changes during updates.

### Phase 3: Full Stack Deployment
Deploy the App Service, Database, Load Balancer, and CloudFront Distribution.

```bash
cd infra
terraform apply -auto-approve
```
*   **Duration**: ~5-10 minutes (CloudFront distribution takes time to provision).
*   **Outputs**: At the end, Terraform will print:
    *   `alb_dns_name`: The public API endpoint.
    *   `cloudfront_domain`: The CDN domain for video segments.

---

## 🔄 Common Operations

### Update Configuration
If you change `services.tf` (e.g., scaling CPU/RAM) or other infra files:
```bash
cd infra
terraform apply -auto-approve
```

### Deploy Code Changes
1.  Update source code.
2.  Build new Docker image with a **new tag** (e.g., `v2`).
3.  Push to ECR.
4.  Update `infra/services.tf`:
    ```hcl
    image = "${aws_ecr_repository.app.repository_url}:v2"
    ```
5.  Run `terraform apply`.

### Check Logs
```bash
# Tail application logs from Fargate
aws logs tail /ecs/myflix-app --follow
```

---

## 🧹 Destruction (Cleanup)
IMPORTANT: Remove resources when finished to avoid billing.

```bash
# 1. Empty the S3 Bucket (Terraform prevents deleting non-empty buckets)
aws s3 rm s3://<YOUR_BUCKET_NAME> --recursive

# 2. Destroy Infrastructure
cd infra
terraform destroy -auto-approve
```
