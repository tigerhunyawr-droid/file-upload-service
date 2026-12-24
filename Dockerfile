# syntax=docker/dockerfile:1
FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app

# Run as a non-root user.
RUN addgroup -S app && adduser -S app -G app
RUN mkdir -p /data/uploads && chown -R app:app /data
USER app

COPY target/file-upload-service-1.0.0.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
