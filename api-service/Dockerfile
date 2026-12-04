FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

COPY fetch-service/.mvn .mvn
COPY fetch-service/mvnw fetch-service/pom.xml ./
RUN ./mvnw -B -q dependency:go-offline

COPY fetch-service/src ./src
RUN ./mvnw -B -q clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]