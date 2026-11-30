# Build inside Docker: no local JDK or Maven needed.
# Build context is services/ because the service inherits services/pom.xml:
#   docker build -f services/auth/Dockerfile services
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY auth/pom.xml auth/
RUN mvn -B -q -f auth/pom.xml dependency:go-offline
COPY auth/src auth/src
RUN mvn -B -q -f auth/pom.xml package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /app/auth/target/app.jar app.jar
USER app
EXPOSE 8081
HEALTHCHECK --interval=15s --timeout=3s --start-period=40s --retries=3   CMD wget -qO- http://localhost:8081/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
