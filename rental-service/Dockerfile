FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -ntp -pl rental-service -am package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /workspace/rental-service/target/rental-service-*.jar app.jar
USER 10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
