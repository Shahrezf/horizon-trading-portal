# Build context is the REPO ROOT (migrations live in /db/migrations):
#   docker build -f backend/Dockerfile .
# On Render: Root Directory = (blank), Dockerfile Path = backend/Dockerfile

FROM maven:3.9-eclipse-temurin-26 AS build
WORKDIR /workspace
COPY backend/pom.xml backend/pom.xml
RUN mvn -B -q -f backend/pom.xml dependency:go-offline
COPY backend/src backend/src
COPY db/migrations db/migrations
RUN mvn -B -q -f backend/pom.xml package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /workspace/backend/target/horizon-backend-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
