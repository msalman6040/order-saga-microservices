# One Dockerfile for every service: docker build --build-arg SERVICE=order-service .
FROM maven:3.9-eclipse-temurin-17 AS build
ARG SERVICE
WORKDIR /app
COPY . .
RUN mvn -B -q -pl ${SERVICE} -am package -DskipTests

FROM eclipse-temurin:17-jre
ARG SERVICE
WORKDIR /app
RUN useradd --system --uid 1001 appuser
COPY --from=build /app/${SERVICE}/target/${SERVICE}-1.0.0.jar app.jar
USER appuser
ENTRYPOINT ["java", "-jar", "app.jar"]
