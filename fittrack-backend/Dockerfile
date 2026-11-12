FROM maven:3.10.0-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src/main ./src/main
RUN mvn -B -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 fittrack && mkdir data && chown fittrack data
COPY --from=build /build/target/fittrack-backend-*.jar /app/app.jar
USER 10001
ENV JAVA_TOOL_OPTIONS="-Xmx224m -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError" \
    SERVER_TOMCAT_THREADS_MAX=32 \
    SERVER_TOMCAT_THREADS_MINSPARE=4 \
    SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE=5
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
