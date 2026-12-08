FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw
COPY src src
RUN ./mvnw -B -DskipTests package
# Extract the executable JAR into Spring Boot's optimized classpath layout.
RUN cp target/*.jar application.jar && \
    java -Djarmode=tools -jar application.jar extract --layers --destination extracted

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system stockflow && useradd --system --gid stockflow stockflow
COPY --from=build /app/extracted/dependencies/ ./
COPY --from=build /app/extracted/spring-boot-loader/ ./
COPY --from=build /app/extracted/snapshot-dependencies/ ./
COPY --from=build /app/extracted/application/ ./
USER stockflow
EXPOSE 8080
# Experiment: favor startup over peak throughput on the small portfolio instance.
# Override JAVA_TOOL_OPTIONS to benchmark standard tiered compilation again.
ENV JAVA_TOOL_OPTIONS="-XX:TieredStopAtLevel=1"
ENTRYPOINT ["java","-XX:MaxRAMPercentage=65.0","-jar","/app/application.jar"]
