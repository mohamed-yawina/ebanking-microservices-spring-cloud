# syntax=docker/dockerfile:1.7
FROM eclipse-temurin:17-jdk AS build

WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw

COPY src/ src/

RUN --mount=type=cache,id=ebanking-maven-repository,target=/root/.m2,sharing=locked \
    for attempt in 1 2 3; do \
      ./mvnw -B -ntp \
        -Dmaven.wagon.http.retryHandler.count=5 \
        -Daether.connector.http.retryHandler.count=5 \
        -DskipTests package && exit 0; \
      echo "Maven build attempt ${attempt}/3 failed; retrying..." >&2; \
      if [ "$attempt" -eq 3 ]; then exit 1; fi; \
      sleep $((attempt * 5)); \
    done

# Stage 2 : Run Spring Boot
FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8761

ENTRYPOINT ["java", "-jar", "app.jar"]