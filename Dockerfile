FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:25-jre
COPY --from=build /app/target/*.jar /app.jar
USER 10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app.jar"]
