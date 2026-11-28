# ---------- Etapa 1: compilar el jar ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline


COPY src src
RUN ./mvnw -B -q package -DskipTests \
  && cp target/*.jar app.jar

# ---------- Etapa 2: imagen final, solo JRE ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

ENV TZ=America/Montevideo \
  JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75" \
  RECEIPTS_STORAGE_PATH=/app/uploads/receipts \
  SERVICE_IMAGES_STORAGE_PATH=/app/uploads/service-images

# Usuario sin privilegios; la carpeta de comprobantes le pertenece.
# Las fotos de servicios (públicas) van en su propio volumen de Azure Files, separado de los comprobantes.
RUN groupadd --system app \
  && useradd --system --gid app --no-create-home app \
  && mkdir -p /app/uploads/receipts /app/uploads/service-images \
  && chown -R app:app /app

COPY --from=build --chown=app:app /app/app.jar app.jar

USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
