FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

COPY api-service/.mvn .mvn
COPY api-service/mvnw api-service/pom.xml ./
RUN ./mvnw -B -q dependency:go-offline

COPY proto /proto
COPY api-service/src ./src
RUN ./mvnw -B -q clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
