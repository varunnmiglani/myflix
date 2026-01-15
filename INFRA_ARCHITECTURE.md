# MyFlix Infrastructure Architecture

This document details the infrastructure architecture for the **MyFlix** application, deployed on AWS using Terraform.

## 🏗 High-Level Architecture
The application uses a **Serverless Container Architecture** on AWS, leveraging **ECS Fargate** for compute, **S3 + CloudFront** for global video delivery, and a **VPC** for secure networking.

### Core Components
| Component | Service | Description |
|-----------|---------|-------------|
| **Compute** | AWS ECS Fargate | Serverless container execution (no EC2 management). |
| **Database** | PostgreSQL | Containerized Postgres running in ECS Fargate (Singleton). |
| **Networking** | AWS VPC | Custom isolated network with public subnets. |
| **Load Balancer** | AWS ALB | Distributes traffic to application containers. |
| **Storage** | AWS S3 | Stores video content efficiently. |
| **CDN** | AWS CloudFront | Caches and delivering content globally with security (Signed Cookies). |
| **Service Discovery** | AWS Cloud Map | DNS-based discovery (`db.myflix.local`) for internal communication. |

---

## 🌐 Networking Deep Dive

### 1. VPC & Subnets
**File**: `infra/network.tf`
- **VPC CIDR**: `10.0.0.0/16`
- **Subnets**: Two Public Subnets (`10.0.1.0/24`, `10.0.2.0/24`) across availability zones `ap-south-1a` and `ap-south-1b`.
- **Internet Gateway**: Attached to allow outbound traffic (e.g., pulling Docker images) and inbound traffic (ALB).

### 2. Traffic Flow (User -> App)
1. **User Request**: User hits the Load Balancer DNS (e.g., `myflix-alb-12345.ap-south-1.elb.amazonaws.com`).
2. **ALB Listener**: The ALB listens on **Port 80** (`infra/alb_cluster.tf`).
3. **Target Group**: Traffic is forwarded to the `myflix-tg` Target Group.
4. **App Container**: The request reaches the Spring Boot app on **Port 8080**.

### 3. Security Groups (Firewalls)
Strict chaining is enforced for security:
- **ALB SG** (`alb-sg`): Allows Inbound `80` from **Anywhere** `0.0.0.0/0`.
- **App SG** (`app-sg`): Allows Inbound `8080` **ONLY** from `alb-sg`.
- **DB SG** (`db-sg`): Allows Inbound `5432` **ONLY** from `app-sg`.

---

## 🚀 Application Services (ECS)

**File**: `infra/services.tf`

### App Service (`myflix-app`)
- **Type**: ECS Fargate Service.
- **Scaling**: Configurable `desired_count`.
- **Networking**: Runs in public subnets with a public IP (required for Fargate to pull images from ECR without a NAT Gateway).
- **Env Vars**:
    - `SPRING_DATASOURCE_URL`: Connects to `jdbc:postgresql://db.myflix.local:5432/myflix`.
    - `CLOUDFRONT_PRIVATE_KEY`: Injected for signing cookies.
- **Logs**: Streamed to CloudWatch Log Group `/ecs/myflix-app`.

### Database Service (`myflix-db`)
- **Type**: ECS Fargate Service (Single task).
- **Service Discovery**: Registered as `db.myflix.local`.
- **Storage**: Ephemeral (in this prototype configuration). **Note**: Data is lost if the task stops. For production, use AWS RDS.

---

## ⚡️ Content Delivery (CloudFront & S3)

**File**: `infra/cloudfront.tf`

This is the most critical part for video streaming performance and security.

### 1. S3 Bucket (Storage)
- Stores raw video files.
- **Not Public**: Direct public access is blocked.
- **Policy**: Only allows access from the CloudFront Identity (OAC).

### 2. CloudFront (CDN)
- **Role**: Caches content at Edge Locations closest to the user.
- **Mapping**: The CloudFront distribution maps to the S3 bucket origin.
- **Behavior**:
    - **Protocol**: HTTPS only.
    - **Caching**: Optimized for GET/HEAD requests.
    - **Security**: **Signed Cookies** are required.
        - The App generates a signed cookie for authenticated users.
        - CloudFront verifies the signature using the **Public Key** uploaded to AWS (`aws_cloudfront_public_key`).
        - If valid, CloudFront serves the file from cache or S3.

### 3. Security Flow (Signed URLs/Cookies)
1. **Key Generation**: A Private/Public key pair is generated (in `cloudfront.tf` or externally).
2. **Setup**: Public key is given to CloudFront. Private key is given to the App.
3. **Runtime**: 
    - User logins -> App uses Private Key to sign a cookie -> Returns cookie to User.
    - User requests video `https://<cf-domain>/video.mp4`.
    - CloudFront checks cookie against Public Key.
    - **Valid**: Video served. **Invalid**: 403 Forbidden.

---

## 🔄 Architecture Interconnection Summary

```mermaid
graph TD
    User((User)) -->|HTTP:80| ALB[Application Load Balancer]
    User -->|HTTPS (Video)| CF[CloudFront CDN]
    
    subgraph VPC
        ALB -->|Forward:8080| App[App Container (Fargate)]
        App -->|JDBC:5432| DB[DB Container (Fargate)]
        App -->|Service Discovery| DNS[Cloud Map (db.myflix.local)]
    end
    
    subgraph Data
        CF -->|OAC Auth| S3[S3 Bucket (Videos)]
    end
    
    App -.->|Logs| CW[CloudWatch Logs]
    App -.->|Pull Image| ECR[ECR Repository]
```
