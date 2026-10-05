# CI/CD Pipeline Setup Guide

This guide will help you set up and configure the CI/CD pipeline for the Itzitzo Auth Gateway.

## Table of Contents

- [Prerequisites](#prerequisites)
- [GitHub Configuration](#github-configuration)
- [AWS Configuration](#aws-configuration)
- [Testing the Pipeline](#testing-the-pipeline)
- [Monitoring and Troubleshooting](#monitoring-and-troubleshooting)

## Prerequisites

Before setting up the CI/CD pipeline, ensure you have:

1. **GitHub Repository**
   - Admin access to the repository
   - Ability to configure secrets and environments

2. **AWS Account**
   - AWS account with appropriate permissions
   - Access to create IAM users/roles
   - Access to ECR, ECS services

3. **Development Environment**
   - JDK 21
   - Gradle 8.6+
   - Docker (for local testing)

## GitHub Configuration

### Step 1: Configure GitHub Secrets

Navigate to your repository Settings → Secrets and variables → Actions

#### For Staging Environment

Add the following secrets:

```
AWS_ACCESS_KEY_ID
AWS_SECRET_ACCESS_KEY
```

#### For Production Environment

Add the following secrets:

```
AWS_ACCESS_KEY_ID_PROD
AWS_SECRET_ACCESS_KEY_PROD
```

**How to obtain AWS credentials:**

1. Log in to AWS Console
2. Go to IAM → Users → Create User
3. Create users for staging and production deployments
4. Attach the policies described in the [IAM Permissions](#iam-permissions) section
5. Create access keys for each user
6. Copy the Access Key ID and Secret Access Key to GitHub Secrets

### Step 2: Configure GitHub Environments

Navigate to Settings → Environments

#### Create Staging Environment

1. Click "New environment"
2. Name it `staging`
3. Add environment URL: `https://staging.itzitzo-auth-gateway.example.com` (update with your actual URL)
4. (Optional) Add deployment protection rules if needed

#### Create Production Environment

1. Click "New environment"
2. Name it `production`
3. Add environment URL: `https://itzitzo-auth-gateway.example.com` (update with your actual URL)
4. **Enable deployment protection rules:**
   - Add required reviewers (recommended: at least 2 reviewers)
   - (Optional) Set a wait timer (e.g., 30 minutes)
   - (Optional) Only allow deployments from protected branches

### Step 3: Update Workflow Configuration

If your AWS resources use different names or regions, update the workflow files:

#### `.github/workflows/ci.yml`

No changes needed - this workflow doesn't use AWS resources.

#### `.github/workflows/deploy-staging.yml`

Update the environment variables at the top of the file:

```yaml
env:
  AWS_REGION: 'us-east-1'  # Update to your region
  ECR_REPOSITORY_SERVICE: 'itzitzo-auth-gateway-service'  # Update if different
  ECR_REPOSITORY_UI: 'itzitzo-auth-gateway-ui'  # Update if different
  ECS_CLUSTER: 'itzitzo-auth-gateway-staging'  # Update to your cluster name
  ECS_SERVICE_SERVICE: 'auth-gateway-service-staging'  # Update to your service name
  ECS_SERVICE_UI: 'auth-gateway-ui-staging'  # Update to your service name
```

Also update the environment URL:

```yaml
environment: 
  name: staging
  url: https://staging.itzitzo-auth-gateway.example.com  # Update to your actual URL
```

#### `.github/workflows/deploy-production.yml`

Update the environment variables similarly:

```yaml
env:
  AWS_REGION: 'us-east-1'  # Update to your region
  ECR_REPOSITORY_SERVICE: 'itzitzo-auth-gateway-service'  # Update if different
  ECR_REPOSITORY_UI: 'itzitzo-auth-gateway-ui'  # Update if different
  ECS_CLUSTER: 'itzitzo-auth-gateway-production'  # Update to your cluster name
  ECS_SERVICE_SERVICE: 'auth-gateway-service-production'  # Update to your service name
  ECS_SERVICE_UI: 'auth-gateway-ui-production'  # Update to your service name
```

And update the environment URLs:

```yaml
environment: 
  name: production
  url: https://itzitzo-auth-gateway.example.com  # Update to your actual URL
```

## AWS Configuration

### Step 1: Create ECR Repositories

Create ECR repositories for your Docker images:

```bash
# Create repository for service
aws ecr create-repository \
    --repository-name itzitzo-auth-gateway-service \
    --region us-east-1

# Create repository for UI
aws ecr create-repository \
    --repository-name itzitzo-auth-gateway-ui \
    --region us-east-1
```

### Step 2: Set Up IAM Permissions

Create IAM users with the following policies:

#### Staging Deployment User Policy

```json
{
    "Version": "2012-10-17",
    "Statement": [
        {
            "Effect": "Allow",
            "Action": [
                "ecr:GetAuthorizationToken",
                "ecr:BatchCheckLayerAvailability",
                "ecr:GetDownloadUrlForLayer",
                "ecr:BatchGetImage",
                "ecr:PutImage",
                "ecr:InitiateLayerUpload",
                "ecr:UploadLayerPart",
                "ecr:CompleteLayerUpload"
            ],
            "Resource": "*"
        },
        {
            "Effect": "Allow",
            "Action": [
                "ecs:DescribeTaskDefinition",
                "ecs:RegisterTaskDefinition",
                "ecs:UpdateService",
                "ecs:DescribeServices"
            ],
            "Resource": "*",
            "Condition": {
                "StringEquals": {
                    "aws:RequestedRegion": "us-east-1"
                }
            }
        },
        {
            "Effect": "Allow",
            "Action": [
                "iam:PassRole"
            ],
            "Resource": "arn:aws:iam::*:role/itzitzo-auth-gateway-*"
        }
    ]
}
```

#### Production Deployment User Policy

Use the same policy as staging but create a separate user for production to follow the principle of least privilege.

### Step 3: Set Up ECS Infrastructure

Follow the detailed instructions in [README-DEPLOYMENT.md](README-DEPLOYMENT.md) to:

1. Create VPC and subnets (if not already existing)
2. Create security groups
3. Set up RDS PostgreSQL database
4. Create ECS clusters for staging and production
5. Create task definitions
6. Create ECS services
7. Set up load balancers
8. Configure AWS Secrets Manager

### Step 4: Update Health Check URLs (Optional)

In the deployment workflows, update the health check commands to use your actual endpoints:

#### In `deploy-staging.yml`:

```yaml
- name: Health check - Service
  run: |
    curl -f https://staging-service.itzitzo-auth-gateway.example.com/actuator/health || exit 1
    
- name: Health check - UI
  run: |
    curl -f https://staging.itzitzo-auth-gateway.example.com/actuator/health || exit 1
```

#### In `deploy-production.yml`:

```yaml
- name: Health check - Service
  run: |
    curl -f https://service.itzitzo-auth-gateway.example.com/actuator/health || exit 1
    
- name: Health check - UI
  run: |
    curl -f https://itzitzo-auth-gateway.example.com/actuator/health || exit 1
```

## Testing the Pipeline

### Test CI Workflow

1. Create a feature branch:
   ```bash
   git checkout -b test-ci-pipeline
   ```

2. Make a small change (e.g., add a comment to README.md)

3. Push and create a pull request:
   ```bash
   git add .
   git commit -m "Test CI pipeline"
   git push origin test-ci-pipeline
   ```

4. Go to GitHub Actions tab and verify:
   - Lint job completes successfully
   - Build job completes successfully
   - Test job completes successfully
   - Security job completes successfully

### Test Staging Deployment

1. Merge your PR to main branch

2. Go to Actions tab and monitor the "Deploy to Staging" workflow

3. Verify:
   - Docker images are built and pushed to ECR
   - ECS services are updated
   - Health checks pass

4. Check your staging environment URL to verify the deployment

### Test Production Deployment

#### Method 1: Using Release Tags

1. Create a release tag:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

2. Go to GitHub → Releases → Draft a new release
   - Choose the tag you just created
   - Add release notes
   - Publish the release

3. Go to Actions tab and monitor the "Deploy to Production" workflow

4. When prompted, approve the deployment in the production environment

#### Method 2: Manual Workflow Dispatch

1. Go to Actions → Deploy to Production

2. Click "Run workflow"

3. Enter the release tag (e.g., `v1.0.0`)

4. Click "Run workflow"

5. Approve the deployment when prompted

## Monitoring and Troubleshooting

### Viewing Workflow Logs

1. Go to Actions tab in your repository
2. Click on the workflow run
3. Click on individual jobs to see detailed logs

### Common Issues

#### Issue: AWS Authentication Failed

**Solution:**
- Verify AWS credentials in GitHub Secrets
- Check IAM user permissions
- Ensure the IAM user has programmatic access enabled

#### Issue: ECR Repository Not Found

**Solution:**
- Verify ECR repository names in workflow files match actual repository names
- Ensure repositories exist in the correct AWS region

#### Issue: ECS Service Update Failed

**Solution:**
- Check ECS service names in workflow files
- Verify task definition exists
- Check ECS service logs in CloudWatch

#### Issue: Build Failures

**Solution:**
- Check Gradle build logs
- Ensure all dependencies are available
- Verify Java and Node.js versions match project requirements

#### Issue: Test Failures

**Solution:**
- Check test logs for specific failures
- Verify PostgreSQL service is running correctly
- Check environment variables for tests

### Monitoring Deployments

1. **GitHub Actions Dashboard:**
   - View workflow runs and their status
   - Check deployment history

2. **AWS ECS Console:**
   - Monitor service status
   - View task health
   - Check deployment events

3. **CloudWatch Logs:**
   - View application logs
   - Monitor errors and warnings
   - Set up alarms for critical issues

### Rolling Back Deployments

#### Automatic Rollback

Both workflows include automatic rollback on failure. If a deployment fails:
- The ECS service is updated to force a new deployment
- Previous task definition is used
- For production, an issue is created automatically

#### Manual Rollback

If you need to manually roll back:

```bash
# Find previous task definition revision
aws ecs describe-services \
    --cluster itzitzo-auth-gateway-production \
    --services auth-gateway-service-production \
    --query 'services[0].deployments'

# Update service to use previous revision
aws ecs update-service \
    --cluster itzitzo-auth-gateway-production \
    --service auth-gateway-service-production \
    --task-definition itzitzo-auth-gateway-service:PREVIOUS_REVISION
```

## Best Practices

1. **Always test in staging first**
   - Never deploy directly to production
   - Verify staging deployment thoroughly

2. **Use semantic versioning for releases**
   - Format: `v{major}.{minor}.{patch}` (e.g., `v1.0.0`)
   - Increment appropriately based on changes

3. **Monitor deployments**
   - Watch the Actions tab during deployments
   - Check application logs after deployment
   - Verify health endpoints

4. **Keep secrets secure**
   - Rotate AWS credentials regularly
   - Never commit secrets to the repository
   - Use AWS Secrets Manager for application secrets

5. **Review and approve production deployments carefully**
   - Check all test results
   - Review changelog and release notes
   - Ensure business stakeholders are informed

6. **Maintain documentation**
   - Update this guide when making changes
   - Document any custom configurations
   - Keep deployment runbooks up to date

## Support

For issues or questions:
1. Check the [Troubleshooting](#monitoring-and-troubleshooting) section
2. Review GitHub Actions logs
3. Check AWS CloudWatch logs
4. Review ECS task events
5. Consult [README-DEPLOYMENT.md](README-DEPLOYMENT.md) for AWS-specific issues

## Additional Resources

- [GitHub Actions Documentation](https://docs.github.com/en/actions)
- [AWS ECS Documentation](https://docs.aws.amazon.com/ecs/)
- [AWS ECR Documentation](https://docs.aws.amazon.com/ecr/)
- [Spring Boot Docker Documentation](https://spring.io/guides/gs/spring-boot-docker/)
