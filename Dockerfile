FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
RUN mvn --batch-mode --no-transfer-progress clean verify

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/paise.jar /app/paise.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/paise.jar"]
