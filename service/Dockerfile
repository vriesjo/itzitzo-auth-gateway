FROM docker.io/library/eclipse-temurin:17-jre-jammy

# Use a fully-qualified base image name (docker.io/library/...) to avoid Buildah
# short-name resolution failures in environments where /etc/containers/registries.conf
# is missing or not configured. Buildah may try to resolve short names which can
# fail under the VFS storage driver or minimal container runtimes.

# Set working directory
WORKDIR /app

# Copy the application JAR (shadowJar creates *-all.jar)
COPY build/libs/*-all.jar app.jar

# Expose the application port
EXPOSE 8081

# Set JVM options for containerized environment
ENV JAVA_OPTS="-Xmx512m -Xms256m"

# Add health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD curl -f http://localhost:8081/feeds || exit 1

# Run the application
CMD ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
