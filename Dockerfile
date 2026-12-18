FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY . .
RUN mvn clean package -DskipTests

FROM eclipse-temurin:21-jre
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-Xmx384m","-jar","/app.jar"]
ENTRYPOINT ["java","-XX:MaxRAMPercentage=50","-XX:MaxMetaspaceSize=128m","-XX:+UseSerialGC","-XX:TieredStopAtLevel=1","-Xss512k","-jar","/app.jar"]