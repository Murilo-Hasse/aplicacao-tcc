# Uma única imagem para os dois modelos de concorrência: quem escolhe é a variável
# VIRTUAL_THREADS, em tempo de execução.
FROM eclipse-temurin:25.0.5.1_2-jdk-jammy AS build
WORKDIR /app
COPY gradlew build.gradle settings.gradle ./
COPY gradle gradle
RUN ./gradlew dependencies --no-daemon > /dev/null
COPY src src
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:25.0.5.1_2-jre-jammy
# curl é usado pelo healthcheck do docker-compose.
RUN apt-get update -qq && apt-get install -y -qq --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
USER nobody
EXPOSE 8080
# As flags da JVM entram por JAVA_TOOL_OPTIONS (ver infra/limites.env).
ENTRYPOINT ["java", "-jar", "app.jar"]
