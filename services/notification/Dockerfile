# Build inside Docker: no local JDK or Maven needed.
# Build context is services/ because the service inherits services/pom.xml:
#   docker build -f services/notification/Dockerfile services
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
# Maven Central mirror: avoids HTTP 429 when many builds share an IP (CI runners).
COPY config/maven-settings.xml /root/.m2/settings.xml
COPY pom.xml .
COPY platform-common platform-common
# Parent POM and the shared library go to the local repository first; the service is then built
# on its own (-f), so the image does not need the other modules of the reactor.
RUN mvn -B -q -N install && mvn -B -q -f platform-common/pom.xml install -DskipTests
COPY notification/pom.xml notification/
RUN mvn -B -q -f notification/pom.xml dependency:go-offline
COPY notification/src notification/src
RUN mvn -B -q -f notification/pom.xml package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /app/notification/target/app.jar app.jar
USER app
EXPOSE 8085
HEALTHCHECK --interval=15s --timeout=3s --start-period=40s --retries=3   CMD wget -qO- http://localhost:8085/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
