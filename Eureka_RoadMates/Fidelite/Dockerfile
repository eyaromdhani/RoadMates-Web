# Stage 1: Build
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN --mount=type=cache,id=m2-cache,target=/root/.m2,sharing=locked \
    mvn -B -q package -DskipTests \
    && find target -maxdepth 1 -name '*.jar' ! -name '*-sources.jar' ! -name '*.original' -exec cp {} /app/app.jar \;

# Stage 2: Runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/app.jar /app/app.jar
ENV JAVA_OPTS=""
EXPOSE 8085
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
