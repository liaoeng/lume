# Stage 1: Build
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY lume-framework/pom.xml lume-framework/
COPY lume-iam/pom.xml lume-iam/
COPY lume-platform/pom.xml lume-platform/
COPY lume-bootstrap/pom.xml lume-bootstrap/
COPY lume-framework/src lume-framework/src
COPY lume-iam/src lume-iam/src
COPY lume-platform/src lume-platform/src
COPY lume-bootstrap/src lume-bootstrap/src
RUN chmod +x mvnw && ./mvnw -B -pl lume-bootstrap -am package -DskipTests

# Stage 2: Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S lume && adduser -S lume -G lume \
    && mkdir -p /app/data/uploads && chown -R lume:lume /app
COPY --chown=lume:lume --from=builder /workspace/lume-bootstrap/target/lume-server.jar app.jar
USER lume
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseZGC", "-jar", "/app/app.jar"]
