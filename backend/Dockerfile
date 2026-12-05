# ---- build
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# ---- runtime (image légère, utilisateur non root)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S sth && adduser -S sth -G sth
COPY --from=build /app/target/sth-backend-*.jar app.jar
USER sth
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseG1GC"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
