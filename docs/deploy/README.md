# Deployment Guide

This guide explains how to deploy the Itzitzo Auth Gateway application to various environments, with a focus on AWS ECS deployment using AWS Secrets Manager for secure credential management.

## Table of Contents

- [Local Development](#local-development)
- [Environment Variables](#environment-variables)
- [AWS ECS Deployment](#aws-ecs-deployment)
- [AWS Secrets Manager Setup](#aws-secrets-manager-setup)
- [IAM Permissions](#iam-permissions)
- [Example ECS Task Definition](#example-ecs-task-definition)

---

## Local Development

### Running Locally with Default Values

The application is configured with sensible defaults that allow it to run locally without any environment variables:

```bash
# Service (Gateway)
./gradlew :service:bootRun

# UI (Frontend)
./gradlew :ui:bootRun
```

### Running Locally with Environment Variables

For local development with custom configuration:

1. **Copy the example environment file:**
   ```bash
   cp .env.example .env
   ```

2. **Edit `.env` with your local values:**
   ```bash
   # Edit with your preferred editor
   nano .env
   ```

3. **Export environment variables:**
   ```bash
   # On Linux/Mac
   export $(cat .env | xargs)
   
   # Or use direnv (recommended)
   # Install: https://direnv.net/
   echo 'dotenv' > .envrc
   direnv allow
   ```

4. **Run the application:**
   ```bash
   ./gradlew :service:bootRun
   ./gradlew :ui:bootRun
   ```

### Using Spring Profiles

You can create profile-specific configuration files:

```bash
# service/src/main/resources/application-dev.yaml
# ui/src/main/resources/application-dev.properties
```

Run with profile:
```bash
SPRING_PROFILES_ACTIVE=dev ./gradlew :service:bootRun
```

**Note:** Profile-specific files are gitignored to prevent committing sensitive data.

---

## Environment Variables

### Required Environment Variables

| Variable | Description | Default Value | Service |
|----------|-------------|---------------|---------|
| `DB_URL` | PostgreSQL database JDBC URL | `jdbc:postgresql://localhost:5434/authgateway` | Service |
| `DB_USERNAME` | Database username | `authgateway` | Service |
| `DB_PASSWORD` | Database password | `authgateway` | Service |
| `JWT_SECRET_KEY` | Base64-encoded JWT signing key | See `.env.example` | Service |
| `ADMIN_USERNAME` | UI admin username | `admin` | UI |
| `ADMIN_PASSWORD` | UI admin password | `password123` | UI |
| `USER_SERVICE_URL` | Backend service URL | `http://localhost:8081` | UI |

### Optional Environment Variables

| Variable | Description | Default Value | Service |
|----------|-------------|---------------|---------|
| `CORS_ALLOWED_ORIGINS` | Comma-separated list of allowed CORS origins | `http://localhost:7070` | Service |
| `CORS_ALLOWED_ORIGIN_PATTERNS` | Comma-separated list of allowed CORS origin patterns | `http://localhost:*` | Service |
| `SERVER_PORT` | Server port | `8080` (Service), `7070` (UI) | Both |
| `SPRING_PROFILES_ACTIVE` | Active Spring profiles | `local` | Both |

---

## AWS ECS Deployment

### Overview

AWS ECS (Elastic Container Service) provides a secure way to deploy containerized applications. This guide uses:
- **AWS Secrets Manager** for storing sensitive credentials
- **ECS Task Definitions** with secrets references
- **IAM Roles** for secure access to secrets

### Prerequisites

1. **AWS CLI configured** with appropriate credentials
2. **ECR repositories** created for service and ui images
3. **RDS PostgreSQL database** provisioned
4. **VPC and Security Groups** configured
5. **ECS Cluster** created

---

## AWS Secrets Manager Setup

### 1. Create Secrets in AWS Secrets Manager

```bash
# Create database credentials secret
aws secretsmanager create-secret \
    --name prod/itzitzo-auth-gateway/db-credentials \
    --description "Database credentials for Itzitzo Auth Gateway" \
    --secret-string '{
        "username": "authgateway_prod",
        "password": "CHANGE_ME_TO_SECURE_PASSWORD"
    }' \
    --region us-east-1

# Create JWT secret key
aws secretsmanager create-secret \
    --name prod/itzitzo-auth-gateway/jwt-secret \
    --description "JWT secret key for Itzitzo Auth Gateway" \
    --secret-string '{
        "secret": "CHANGE_ME_TO_NEW_BASE64_ENCODED_SECRET"
    }' \
    --region us-east-1

# Create admin credentials for UI
aws secretsmanager create-secret \
    --name prod/itzitzo-auth-gateway/admin-credentials \
    --description "Admin credentials for Itzitzo Auth Gateway UI" \
    --secret-string '{
        "username": "admin",
        "password": "CHANGE_ME_TO_SECURE_PASSWORD"
    }' \
    --region us-east-1
```

### 2. Generate a Secure JWT Secret

```bash
# Generate a new 256-bit secret and base64 encode it
openssl rand -base64 32
```

### 3. Retrieve Secret ARNs

```bash
# Get the ARN for each secret
aws secretsmanager describe-secret \
    --secret-id prod/itzitzo-auth-gateway/db-credentials \
    --query 'ARN' \
    --output text

aws secretsmanager describe-secret \
    --secret-id prod/itzitzo-auth-gateway/jwt-secret \
    --query 'ARN' \
    --output text

aws secretsmanager describe-secret \
    --secret-id prod/itzitzo-auth-gateway/admin-credentials \
    --query 'ARN' \
    --output text
```

Save these ARNs - you'll need them in your ECS task definition.

---

## IAM Permissions

### ECS Task Execution Role

Create an IAM role for ECS task execution with the following policy:

```json
{
    "Version": "2012-10-17",
    "Statement": [
        {
            "Effect": "Allow",
            "Action": [
                "secretsmanager:GetSecretValue",
                "secretsmanager:DescribeSecret"
            ],
            "Resource": [
                "arn:aws:secretsmanager:us-east-1:ACCOUNT_ID:secret:prod/itzitzo-auth-gateway/*"
            ]
        },
        {
            "Effect": "Allow",
            "Action": [
                "ecr:GetAuthorizationToken",
                "ecr:BatchCheckLayerAvailability",
                "ecr:GetDownloadUrlForLayer",
                "ecr:BatchGetImage"
            ],
            "Resource": "*"
        },
        {
            "Effect": "Allow",
            "Action": [
                "logs:CreateLogStream",
                "logs:PutLogEvents"
            ],
            "Resource": "*"
        }
    ]
}
```

### Trust Policy

```json
{
    "Version": "2012-10-17",
    "Statement": [
        {
            "Effect": "Allow",
            "Principal": {
                "Service": "ecs-tasks.amazonaws.com"
            },
            "Action": "sts:AssumeRole"
        }
    ]
}
```

### Create the Role

```bash
# Create the role
aws iam create-role \
    --role-name itzitzo-auth-gateway-ecs-execution-role \
    --assume-role-policy-document file://trust-policy.json

# Attach the custom policy
aws iam put-role-policy \
    --role-name itzitzo-auth-gateway-ecs-execution-role \
    --policy-name SecretsManagerAccess \
    --policy-document file://secrets-policy.json

# Attach AWS managed policy for ECS task execution
aws iam attach-role-policy \
    --role-name itzitzo-auth-gateway-ecs-execution-role \
    --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy
```

---

## Example ECS Task Definition

### Service Container (Gateway) Task Definition

```json
{
    "family": "itzitzo-auth-gateway-service",
    "networkMode": "awsvpc",
    "requiresCompatibilities": ["FARGATE"],
    "cpu": "512",
    "memory": "1024",
    "executionRoleArn": "arn:aws:iam::ACCOUNT_ID:role/itzitzo-auth-gateway-ecs-execution-role",
    "taskRoleArn": "arn:aws:iam::ACCOUNT_ID:role/itzitzo-auth-gateway-ecs-task-role",
    "containerDefinitions": [
        {
            "name": "auth-gateway-service",
            "image": "ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/itzitzo-auth-gateway-service:latest",
            "portMappings": [
                {
                    "containerPort": 8080,
                    "protocol": "tcp"
                }
            ],
            "environment": [
                {
                    "name": "SPRING_PROFILES_ACTIVE",
                    "value": "prod"
                },
                {
                    "name": "DB_URL",
                    "value": "jdbc:postgresql://your-rds-endpoint.us-east-1.rds.amazonaws.com:5432/authgateway"
                },
                {
                    "name": "USER_SERVICE_URL",
                    "value": "http://auth-gateway-service.local:8080"
                },
                {
                    "name": "CORS_ALLOWED_ORIGINS",
                    "value": "https://your-domain.com"
                },
                {
                    "name": "CORS_ALLOWED_ORIGIN_PATTERNS",
                    "value": "https://*.your-domain.com"
                },
                {
                    "name": "SERVER_PORT",
                    "value": "8080"
                }
            ],
            "secrets": [
                {
                    "name": "DB_USERNAME",
                    "valueFrom": "arn:aws:secretsmanager:us-east-1:ACCOUNT_ID:secret:prod/itzitzo-auth-gateway/db-credentials:username::"
                },
                {
                    "name": "DB_PASSWORD",
                    "valueFrom": "arn:aws:secretsmanager:us-east-1:ACCOUNT_ID:secret:prod/itzitzo-auth-gateway/db-credentials:password::"
                },
                {
                    "name": "JWT_SECRET_KEY",
                    "valueFrom": "arn:aws:secretsmanager:us-east-1:ACCOUNT_ID:secret:prod/itzitzo-auth-gateway/jwt-secret:secret::"
                }
            ],
            "logConfiguration": {
                "logDriver": "awslogs",
                "options": {
                    "awslogs-group": "/ecs/itzitzo-auth-gateway-service",
                    "awslogs-region": "us-east-1",
                    "awslogs-stream-prefix": "ecs"
                }
            },
            "healthCheck": {
                "command": [
                    "CMD-SHELL",
                    "curl -f http://localhost:8080/actuator/health || exit 1"
                ],
                "interval": 30,
                "timeout": 5,
                "retries": 3,
                "startPeriod": 60
            }
        }
    ]
}
```

### UI Container Task Definition

```json
{
    "family": "itzitzo-auth-gateway-ui",
    "networkMode": "awsvpc",
    "requiresCompatibilities": ["FARGATE"],
    "cpu": "512",
    "memory": "1024",
    "executionRoleArn": "arn:aws:iam::ACCOUNT_ID:role/itzitzo-auth-gateway-ecs-execution-role",
    "taskRoleArn": "arn:aws:iam::ACCOUNT_ID:role/itzitzo-auth-gateway-ecs-task-role",
    "containerDefinitions": [
        {
            "name": "auth-gateway-ui",
            "image": "ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/itzitzo-auth-gateway-ui:latest",
            "portMappings": [
                {
                    "containerPort": 7070,
                    "protocol": "tcp"
                }
            ],
            "environment": [
                {
                    "name": "SPRING_PROFILES_ACTIVE",
                    "value": "prod"
                },
                {
                    "name": "USER_SERVICE_URL",
                    "value": "http://auth-gateway-service.local:8080"
                },
                {
                    "name": "SERVER_PORT",
                    "value": "7070"
                }
            ],
            "secrets": [
                {
                    "name": "ADMIN_USERNAME",
                    "valueFrom": "arn:aws:secretsmanager:us-east-1:ACCOUNT_ID:secret:prod/itzitzo-auth-gateway/admin-credentials:username::"
                },
                {
                    "name": "ADMIN_PASSWORD",
                    "valueFrom": "arn:aws:secretsmanager:us-east-1:ACCOUNT_ID:secret:prod/itzitzo-auth-gateway/admin-credentials:password::"
                }
            ],
            "logConfiguration": {
                "logDriver": "awslogs",
                "options": {
                    "awslogs-group": "/ecs/itzitzo-auth-gateway-ui",
                    "awslogs-region": "us-east-1",
                    "awslogs-stream-prefix": "ecs"
                }
            },
            "healthCheck": {
                "command": [
                    "CMD-SHELL",
                    "curl -f http://localhost:7070/actuator/health || exit 1"
                ],
                "interval": 30,
                "timeout": 5,
                "retries": 3,
                "startPeriod": 60
            }
        }
    ]
}
```

### Register Task Definitions

```bash
# Register service task definition
aws ecs register-task-definition \
    --cli-input-json file://service-task-definition.json

# Register UI task definition
aws ecs register-task-definition \
    --cli-input-json file://ui-task-definition.json
```

---

## Deployment Steps

### 1. Build and Push Docker Images

```bash
# Build service image
./gradlew :service:bootBuildImage --imageName=itzitzo-auth-gateway-service:latest

# Build UI image
./gradlew :ui:bootBuildImage --imageName=itzitzo-auth-gateway-ui:latest

# Tag and push to ECR
aws ecr get-login-password --region us-east-1 | docker login --username AWS --password-stdin ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com

docker tag itzitzo-auth-gateway-service:latest ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/itzitzo-auth-gateway-service:latest
docker push ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/itzitzo-auth-gateway-service:latest

docker tag itzitzo-auth-gateway-ui:latest ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/itzitzo-auth-gateway-ui:latest
docker push ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/itzitzo-auth-gateway-ui:latest
```

### 2. Create ECS Service

```bash
# Create service
aws ecs create-service \
    --cluster itzitzo-auth-gateway-cluster \
    --service-name auth-gateway-service \
    --task-definition itzitzo-auth-gateway-service:1 \
    --desired-count 2 \
    --launch-type FARGATE \
    --network-configuration "awsvpcConfiguration={subnets=[subnet-xxx,subnet-yyy],securityGroups=[sg-xxx],assignPublicIp=DISABLED}" \
    --load-balancers "targetGroupArn=arn:aws:elasticloadbalancing:us-east-1:ACCOUNT_ID:targetgroup/auth-gateway-service-tg/xxx,containerName=auth-gateway-service,containerPort=8080"

# Create UI service
aws ecs create-service \
    --cluster itzitzo-auth-gateway-cluster \
    --service-name auth-gateway-ui \
    --task-definition itzitzo-auth-gateway-ui:1 \
    --desired-count 2 \
    --launch-type FARGATE \
    --network-configuration "awsvpcConfiguration={subnets=[subnet-xxx,subnet-yyy],securityGroups=[sg-xxx],assignPublicIp=DISABLED}" \
    --load-balancers "targetGroupArn=arn:aws:elasticloadbalancing:us-east-1:ACCOUNT_ID:targetgroup/auth-gateway-ui-tg/xxx,containerName=auth-gateway-ui,containerPort=7070"
```

---

## Security Best Practices

1. **Rotate Secrets Regularly**
   - Use AWS Secrets Manager automatic rotation for database credentials
   - Rotate JWT secret keys periodically

2. **Use VPC Endpoints**
   - Configure VPC endpoints for Secrets Manager to avoid internet traffic

3. **Least Privilege IAM Policies**
   - Grant only necessary permissions to task execution role
   - Use resource-based policies where possible

4. **Enable CloudWatch Logs**
   - Monitor application logs for security events
   - Set up alarms for suspicious activity

5. **Network Isolation**
   - Place ECS tasks in private subnets
   - Use security groups to restrict traffic

6. **Container Security**
   - Scan Docker images for vulnerabilities
   - Use minimal base images
   - Keep dependencies up to date

---

## Troubleshooting

### Cannot Access Secrets

**Issue:** Task fails to start with "Cannot retrieve secret" error

**Solution:**
1. Verify IAM execution role has correct permissions
2. Check secret ARN format is correct
3. Ensure secret exists in the same region as ECS

### Database Connection Failures

**Issue:** Application cannot connect to RDS database

**Solution:**
1. Verify security group rules allow traffic from ECS tasks
2. Check DB_URL is correct and includes port
3. Verify database credentials in Secrets Manager
4. Ensure RDS is in the same VPC or VPC peering is configured

### Environment Variables Not Applied

**Issue:** Application uses default values instead of environment variables

**Solution:**
1. Verify environment variables are set in task definition
2. Check secrets are properly referenced with correct ARN format
3. Review CloudWatch logs for startup errors

---

## Additional Resources

- [AWS ECS Documentation](https://docs.aws.amazon.com/ecs/)
- [AWS Secrets Manager Documentation](https://docs.aws.amazon.com/secretsmanager/)
- [Spring Boot Externalized Configuration](https://docs.spring.io/spring-boot/docs/current/reference/html/features.html#features.external-config)
- [Docker with Spring Boot](https://spring.io/guides/gs/spring-boot-docker/)

---

## Support

For issues or questions:
1. Check CloudWatch logs in `/ecs/itzitzo-auth-gateway-*`
2. Review ECS task events in AWS Console
3. Verify IAM permissions and secret configurations
4. Consult application logs for startup errors
