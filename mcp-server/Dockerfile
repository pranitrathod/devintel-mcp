FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -B -pl mcp-server -am package -DskipTests
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/mcp-server/target/mcp-server-0.1.0-SNAPSHOT.jar app.jar
USER 10001
ENTRYPOINT ["java","-jar","app.jar"]