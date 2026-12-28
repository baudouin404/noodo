# --- Etape 1 : compilation du jar Spring Boot avec Maven Wrapper ---
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
# Cache les dependances Maven avant de copier les sources.
COPY pom.xml mvnw ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline
COPY src src
# Compile sans executer les tests et extrait les couches du jar (layered jar).
RUN ./mvnw -B -q -DskipTests package && java -Djarmode=tools -jar target/noodo-api.jar extract --layers --destination /layers

# --- Etape 2 : image d'execution JRE minimale ---
FROM eclipse-temurin:21-jre
# Utilisateur non privilegie pour limiter l'impact d'une compromission.
RUN groupadd -r noodo && useradd -r -g noodo noodo
WORKDIR /app
# Copie des couches dans l'ordre de moindre changement pour optimiser le cache Docker.
COPY --from=build /layers/dependencies/ ./
COPY --from=build /layers/spring-boot-loader/ ./
COPY --from=build /layers/snapshot-dependencies/ ./
COPY --from=build /layers/application/ ./
USER noodo
# Port HTTP expose par l'API.
EXPOSE 8080
# Sonde de sante utilisee par Docker/ECS (endpoint de liveness Actuator).
HEALTHCHECK --interval=30s --timeout=3s --retries=3 CMD wget -qO- http://localhost:8080/actuator/health/liveness || exit 1
ENTRYPOINT ["java","-jar","noodo-api.jar"]
