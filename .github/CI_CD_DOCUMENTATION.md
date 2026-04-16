# CI/CD Pipeline Documentation

## Overview

This repository uses GitHub Actions for Continuous Integration (CI) to automatically validate code changes. The pipeline runs on every pull request and push to the main branch.

## Workflow Files

### `.github/workflows/ci.yml`

The main CI workflow that includes:

1. **Build and Test Job**: Builds the project and runs all tests
2. **Code Quality Checks Job**: Performs linting and code quality validation

## Build and Test Job

### Requirements

- Java 21 (Temurin distribution)
- PostgreSQL 15 (provided as a GitHub Actions service)
- Gradle (using wrapper)

### Steps

1. **Checkout**: Retrieves the repository code
2. **Setup Java**: Installs Java 21
3. **Cache Dependencies**: Caches Gradle dependencies for faster builds
4. **Database Setup**: Runs Flyway migrations to set up the PostgreSQL schema
5. **JOOQ Code Generation**: Generates JOOQ classes from the database schema
6. **Build**: Compiles the project and packages it into a JAR file
7. **Test**: Runs all JUnit tests
8. **Upload Artifacts**: Stores test results and build artifacts

### Artifacts

The workflow produces the following artifacts:

- **test-results**: JUnit test results in XML format (30-day retention)
- **test-reports**: HTML test reports (30-day retention)
- **application-jar**: Built JAR file (30-day retention)

## Code Quality Checks Job

This job runs code quality checks without requiring a full database setup.

### Current Checks

- Gradle check task (compilation verification)

### Future Enhancements

You can add additional linting and code quality tools:

#### Kotlin Lint (ktlint)

1. Add to `build.gradle`:
```gradle
plugins {
    id("org.jlleitschuh.gradle.ktlint") version "11.6.1"
}
```

2. Add step to workflow:
```yaml
- name: Run ktlint
  run: ./gradlew ktlintCheck
```

#### Detekt (Kotlin static analysis)

1. Add to `build.gradle`:
```gradle
plugins {
    id("io.gitlab.arturbosch.detekt") version "1.23.1"
}
```

2. Add step to workflow:
```yaml
- name: Run Detekt
  run: ./gradlew detekt
```

#### Checkstyle (Java)

1. Add to `build.gradle`:
```gradle
plugins {
    id "checkstyle"
}
```

2. Add step to workflow:
```yaml
- name: Run Checkstyle
  run: ./gradlew checkstyleMain checkstyleTest
```

## Triggering the Workflow

The workflow automatically runs on:

- **Pull Requests**: Any PR targeting the `main` branch
- **Pushes**: Direct pushes to the `main` branch

## Viewing Results

1. Go to the **Actions** tab in the GitHub repository
2. Click on the workflow run to view details
3. View job logs by clicking on individual jobs
4. Download artifacts from the workflow run summary

## Troubleshooting

### JOOQ Code Generation Fails

If JOOQ code generation fails, ensure:
- PostgreSQL service is running (check health checks)
- Flyway migrations are applied correctly
- Database schema matches JOOQ configuration in `build.gradle`

### Test Failures

- Check test logs in the workflow output
- Download test reports artifact for detailed HTML reports
- Tests require database connection - ensure PostgreSQL service is healthy

### Build Performance

The workflow uses caching to improve performance:
- Gradle dependencies are cached between runs
- Cache is invalidated when `build.gradle` or `gradle-wrapper.properties` changes

## No Deployment Steps

**Important**: This CI pipeline does NOT include deployment steps. It focuses on:
- Code validation
- Testing
- Building artifacts

Any deployment process should be handled separately in the future, maintaining clear separation between CI and CD.

## Maintenance

### Updating Dependencies

When updating GitHub Actions:

```yaml
# Check for updates at: https://github.com/actions
- uses: actions/checkout@v4       # Update version as needed
- uses: actions/setup-java@v4     # Update version as needed
- uses: actions/cache@v4          # Update version as needed
- uses: actions/upload-artifact@v4 # Update version as needed
```

### Modifying PostgreSQL Version

To change the PostgreSQL version:

```yaml
services:
  postgres:
    image: postgres:15-alpine  # Change version here
```

### Adjusting Java Version

To change the Java version:

```yaml
env:
  JAVA_VERSION: '21'  # Update this
```

Also update in `build.gradle`:

```gradle
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)  // Update this
    }
}
```

## Support

For issues with the CI/CD pipeline:
1. Check the workflow logs in GitHub Actions
2. Review this documentation for configuration guidance
3. Open an issue in the repository with workflow run details
