# Build the jar
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B -DskipTests package

# Run it as a non-root user
FROM eclipse-temurin:21-jre
WORKDIR /app
# Render makes /etc/secrets readable only to root and group 1000
RUN groupadd --non-unique --gid 1000 secrets && useradd --system --no-create-home --gid 1000 app
COPY --from=build /app/target/oastudio-api-*.jar app.jar
USER app
# Render's free instance has 512 MB; let the JVM use most of it
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 10000
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
