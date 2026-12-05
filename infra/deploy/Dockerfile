# The server image for the cloud VM. The jar is built on a developer PC (server: gradlew bootJar)
# and copied next to this file as app.jar, so the small VM never has to run Gradle.
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app && mkdir -p /app/uploads && chown app:app /app/uploads
COPY app.jar /app/app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
