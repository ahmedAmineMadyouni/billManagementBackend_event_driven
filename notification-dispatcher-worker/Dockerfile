# ========================================
# Generic Dockerfile Template for Bills Management Microservices
# Replace SERVICE_NAME and SERVICE_PORT with actual values
# ========================================

# Stage 1: Build
FROM maven:3.9-eclipse-temurin-21-alpine AS build

WORKDIR /app

# Copy parent pom and common module first (for better caching)
COPY pom.xml .
COPY common/pom.xml common/
COPY common/src common/src

# Copy the specific service
# Replace SERVICE_NAME with actual service name
COPY notification-dispatcher-worker/pom.xml notification-dispatcher-worker/
COPY notification-dispatcher-worker/src notification-dispatcher-worker/src

# Build the application
# Replace SERVICE_NAME with actual service name
RUN mvn clean package -DskipTests -pl notification-dispatcher-worker -am

# Stage 2: Runtime
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

# Install wget for healthchecks
RUN apk add --no-cache wget

# Create non-root user
RUN addgroup -g 1001 spring && \
    adduser -D -u 1001 -G spring spring

# Copy the JAR from build stage
# Replace SERVICE_NAME with actual service name
COPY --from=build /app/notification-dispatcher-worker/target/*.jar app.jar

# Change ownership
RUN chown spring:spring app.jar

USER spring

# Health check
# Replace SERVICE_PORT with actual port
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost:8086/actuator/health || exit 1

# Replace SERVICE_PORT with actual port
EXPOSE 8086

# JVM options for container
ENTRYPOINT ["java", \
            "-XX:+UseContainerSupport", \
            "-XX:MaxRAMPercentage=75.0", \
            "-Djava.security.egd=file:/dev/./urandom", \
            "-jar", \
            "app.jar"]


