FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY discovery-service/pom.xml .
RUN mvn dependency:go-offline -B
COPY discovery-service/src ./src
RUN mvn package -DskipTests -B
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
EXPOSE 8761
ENTRYPOINT ["java", "-jar", "app.jar"]
