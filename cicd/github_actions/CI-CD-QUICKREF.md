# CI/CD Quick Reference

Quick reference guide for common CI/CD operations in the itzitzo-auth-gateway repository.

## Workflows Overview

| Workflow | Trigger | Purpose |
|----------|---------|---------|
| CI | Push/PR to main | Build, test, lint, security scan |
| Deploy to Staging | Push to main | Automatic staging deployment |
| Deploy to Production | Release tag or manual | Production deployment with approval |

## Common Operations

### Creating a Pull Request

```bash
# Create feature branch
git checkout -b feature/your-feature-name

# Make changes and commit
git add .
git commit -m "Description of changes"

# Push and create PR
git push origin feature/your-feature-name
```

**What happens:**
- CI workflow runs automatically
- Lint, build, test, and security checks execute
- PR status shows pass/fail
- PR can be merged after approval and all checks pass

### Deploying to Staging

**Automatic:**
1. Merge PR to main branch
2. Staging deployment starts automatically
3. Monitor in Actions tab

**Manual re-run:**
1. Go to Actions → Deploy to Staging
2. Click on latest run
3. Click "Re-run all jobs"

### Deploying to Production

#### Option 1: Using Release Tags (Recommended)

```bash
# Create and push tag
git tag -a v1.0.0 -m "Release version 1.0.0"
git push origin v1.0.0

# Create GitHub release
# Go to GitHub → Releases → Draft a new release
# Select your tag, add release notes, publish
```

#### Option 2: Manual Workflow Dispatch

1. Go to Actions → Deploy to Production
2. Click "Run workflow"
3. Enter release tag (e.g., `v1.0.0`)
4. Click "Run workflow"
5. Wait for approval notification
6. Approve deployment in production environment

### Semantic Versioning

Follow [Semantic Versioning](https://semver.org/) for releases:

- `v1.0.0` - Major.Minor.Patch
- **Major** (v2.0.0) - Breaking changes
- **Minor** (v1.1.0) - New features, backward compatible
- **Patch** (v1.0.1) - Bug fixes, backward compatible

### Monitoring Workflows

#### View Running Workflows
1. Go to Actions tab
2. Click on workflow name
3. Click on specific run to see details

#### View Logs
1. Open workflow run
2. Click on job name (e.g., "Build Application")
3. Expand steps to see detailed logs

#### Check Deployment Status
1. Go to repository main page
2. Check badges at top of README
3. Or go to Actions → Workflows

### Troubleshooting Failed Workflows

#### CI Failures

**Build Failed:**
```bash
# Run build locally
./gradlew build

# Check for compilation errors
./gradlew compileKotlin compileJava
```

**Tests Failed:**
```bash
# Run tests locally
./gradlew test

# Run specific test
./gradlew test --tests "TestClassName"

# Check test reports
open ui/build/reports/tests/test/index.html
```

**Lint Failed:**
```bash
# Run ktlint locally
./gradlew ktlintCheck

# Auto-fix lint issues
./gradlew ktlintFormat
```

**Security Scan Failed:**
- Review Trivy scan results in workflow logs
- Check for vulnerable dependencies
- Update dependencies or add exceptions if false positive

#### Deployment Failures

**Authentication Error:**
- Verify AWS credentials in GitHub Secrets
- Check IAM user permissions
- Ensure credentials haven't expired

**ECS Update Failed:**
- Check ECS service status in AWS Console
- Verify task definition exists
- Check CloudWatch logs for container errors

**Image Push Failed:**
- Verify ECR repository exists
- Check IAM permissions for ECR
- Ensure disk space available for image build

### Rolling Back Deployments

#### Automatic Rollback
- Workflows automatically roll back on failure
- Check Actions tab for rollback status
- For production, a GitHub issue is created

#### Manual Rollback

**Staging:**
```bash
aws ecs update-service \
  --cluster itzitzo-auth-gateway-staging \
  --service auth-gateway-service-staging \
  --force-new-deployment \
  --region us-east-1
```

**Production:**
```bash
aws ecs update-service \
  --cluster itzitzo-auth-gateway-production \
  --service auth-gateway-service-production \
  --task-definition itzitzo-auth-gateway-service:PREVIOUS_REVISION \
  --region us-east-1
```

### Secrets Management

#### Adding/Updating GitHub Secrets

1. Go to Settings → Secrets and variables → Actions
2. Click "New repository secret" or update existing
3. Add secret name and value
4. Click "Add secret"

**Required Secrets:**
- `AWS_ACCESS_KEY_ID` (staging)
- `AWS_SECRET_ACCESS_KEY` (staging)
- `AWS_ACCESS_KEY_ID_PROD` (production)
- `AWS_SECRET_ACCESS_KEY_PROD` (production)

#### Rotating Secrets

1. Create new AWS access keys
2. Update GitHub secrets
3. Test deployment to verify
4. Delete old AWS access keys

### Environment Configuration

#### Updating Staging Environment

1. Go to Settings → Environments → staging
2. Update environment variables or protection rules
3. Changes apply to next deployment

#### Updating Production Environment

1. Go to Settings → Environments → production
2. Recommended protection rules:
   - Required reviewers: 2+
   - Prevent self-review
   - Restrict to main branch

### Workflow Customization

#### Changing AWS Region

Edit workflow files:
```yaml
env:
  AWS_REGION: 'us-west-2'  # Change to your region
```

#### Changing Resource Names

Update in workflow files:
```yaml
env:
  ECR_REPOSITORY_SERVICE: 'your-service-name'
  ECS_CLUSTER: 'your-cluster-name'
  ECS_SERVICE_SERVICE: 'your-service-name'
```

#### Adjusting Build Cache

In workflow steps:
```yaml
- name: Set up JDK
  uses: actions/setup-java@v4
  with:
    cache: 'gradle'  # Uses Gradle caching
```

To clear cache: Settings → Actions → Caches → Delete

## Workflow Badges

Add to your own README.md:

```markdown
[![CI](https://github.com/YOUR_USERNAME/REPO_NAME/actions/workflows/ci.yml/badge.svg)](https://github.com/YOUR_USERNAME/REPO_NAME/actions/workflows/ci.yml)
```

## Best Practices

1. **Always test locally first**
   ```bash
   ./gradlew clean build test ktlintCheck
   ```

2. **Write descriptive commit messages**
   ```bash
   git commit -m "Add user authentication feature"
   ```

3. **Keep PRs focused and small**
   - One feature/fix per PR
   - Easier to review and test

4. **Test in staging before production**
   - Verify all functionality
   - Check logs and metrics
   - Wait for any issues to surface

5. **Use semantic versioning**
   - Clear version history
   - Easy to track changes
   - Helps with rollbacks

6. **Monitor after deployment**
   - Check application logs
   - Verify metrics
   - Test critical functionality

7. **Document significant changes**
   - Update README
   - Add release notes
   - Update changelog

## Useful Commands

### Local Development

```bash
# Build all modules
./gradlew build

# Run tests
./gradlew test

# Run service
./gradlew :service:bootRun

# Run UI
./gradlew :ui:bootRun

# Lint code
./gradlew ktlintCheck

# Fix lint issues
./gradlew ktlintFormat

# Build Docker images
./gradlew :service:bootBuildImage
./gradlew :ui:bootBuildImage
```

### Git Operations

```bash
# Create feature branch
git checkout -b feature/name

# Check status
git status

# Stage changes
git add .

# Commit
git commit -m "message"

# Push
git push origin branch-name

# Create tag
git tag -a v1.0.0 -m "Release 1.0.0"
git push origin v1.0.0

# List tags
git tag -l
```

### AWS Operations

```bash
# List ECR images
aws ecr list-images \
  --repository-name itzitzo-auth-gateway-service \
  --region us-east-1

# Describe ECS service
aws ecs describe-services \
  --cluster itzitzo-auth-gateway-production \
  --services auth-gateway-service-production \
  --region us-east-1

# View ECS tasks
aws ecs list-tasks \
  --cluster itzitzo-auth-gateway-production \
  --service-name auth-gateway-service-production \
  --region us-east-1

# Get CloudWatch logs
aws logs tail /ecs/itzitzo-auth-gateway-service \
  --follow \
  --region us-east-1
```

## Support

For detailed setup instructions: [CI-CD-SETUP.md](CI-CD-SETUP.md)

For deployment details: [README-DEPLOYMENT.md](README-DEPLOYMENT.md)

For issues or questions:
1. Check workflow logs in Actions tab
2. Review CloudWatch logs
3. Consult troubleshooting section above
4. Check AWS Console for service status
