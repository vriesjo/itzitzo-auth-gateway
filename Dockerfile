FROM docker.io/library/eclipse-temurin:21-jre-jammy

# Use a fully-qualified base image name (docker.io/library/...) to avoid Buildah
# short-name resolution failures in environments where /etc/containers/registries.conf
# is missing or not configured. Buildah may try to resolve short names which can
# fail under the VFS storage driver or minimal container runtimes.

# Set working directory
WORKDIR /app

# Copy the application JAR (shadowJar creates *-all.jar)
COPY service/build/libs/service.jar app.jar

ENV SERVER_PORT=8082

# Expose the application port
EXPOSE 8082

# Set JVM options for containerized environment
ENV JAVA_OPTS="-Xmx512m -Xms256m"

# Set the Spring active profile (default to 'prod', can be overridden at runtime)
ENV SPRING_PROFILES_ACTIVE=local,acc

# Add health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD curl -f http://localhost:8082/gateway/users || exit 1

# Run the application
CMD ["sh", "-c", "java $JAVA_OPTS -jar app.jar --spring.profiles.active=$SPRING_PROFILES_ACTIVE"]
