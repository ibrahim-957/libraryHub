FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /workspace

# Copy only build config first so dependency resolution is cached
# as its own Docker layer — source changes won't invalidate it.
COPY gradlew .
COPY gradle gradle
COPY build.gradle settings.gradle ./
RUN chmod +x gradlew
RUN ./gradlew dependencies --no-daemon

# Now copy source and build the real jar
COPY src src
RUN ./gradlew bootJar --no-daemon -x test

# ---------- Runtime stage ----------
FROM eclipse-temurin:25-jre-noble
WORKDIR /app

# Run as non-root
RUN groupadd --system spring && useradd --system --gid spring spring
USER spring:spring

COPY --from=build /workspace/build/libs/user-service-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]