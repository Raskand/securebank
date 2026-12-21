# syntax=docker/dockerfile:1
# Gün 19: bank-service imajı, çok aşamalı (multi-stage).
#   1) build: Maven + JDK ile derle, Spring Boot jar'ını katmanlara ayır
#   2) runtime: sadece JRE + uygulama katmanları. Maven, JDK, kaynak kod son imaja girmez (küçük imaj, az saldırı yüzeyi)

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
# Önce sadece pom: bağımlılık katmanı, kod değişince yeniden indirilmez (Docker katman önbelleği)
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline || true
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
 && cp "$(ls target/*.jar | grep -v original | head -1)" app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted \
 && mkdir -p extracted/dependencies extracted/spring-boot-loader extracted/snapshot-dependencies extracted/application

FROM eclipse-temurin:21-jre-alpine
# Root olmayan kullanıcı: konteynerden kaçış durumunda yetki sınırlı
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
# Az değişenden çok değişene: bağımlılıklar → loader → snapshot → uygulama kodu. Kod değişince sadece son katman yeniden itilir.
COPY --from=build /src/extracted/dependencies/ ./
COPY --from=build /src/extracted/spring-boot-loader/ ./
COPY --from=build /src/extracted/snapshot-dependencies/ ./
COPY --from=build /src/extracted/application/ ./
USER app
EXPOSE 8080
# Konteyner belleğine göre heap (sabit -Xmx yerine); JarLauncher katmanlı düzenden başlatır
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "org.springframework.boot.loader.launch.JarLauncher"]
