FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -q package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /build/target/ad-aggregator.jar /app/ad-aggregator.jar
ENTRYPOINT ["java", "-jar", "/app/ad-aggregator.jar"]
