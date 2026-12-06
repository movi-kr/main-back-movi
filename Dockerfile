# syntax=docker/dockerfile:1

############################
# 1) Build stage: JDK 21 + Gradle Wrapper
############################
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

# 의존성 레이어 캐시: 빌드 스크립트가 바뀌지 않으면 재다운로드하지 않음
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon dependencies > /dev/null

COPY src ./src
# 테스트는 배포 전에 별도로 실행(./gradlew test)하므로 이미지 빌드에서는 제외
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon bootJar -x test \
 && cp build/libs/*.jar application.jar \
 && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

############################
# 2) Runtime stage: JRE 21 only (no JDK, no Gradle, no sources)
############################
FROM eclipse-temurin:21-jre-noble AS runtime

# non-root 전용 사용자 (로그인 셸·홈 없음)
RUN groupadd --system --gid 10001 movi \
 && useradd --system --uid 10001 --gid movi --no-create-home --shell /usr/sbin/nologin movi

WORKDIR /app
# 변경 빈도가 낮은 레이어부터 복사 (Spring Boot layered jar)
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER 10001:10001
EXPOSE 8080

# 컨테이너 메모리 제한 기준으로 힙 크기 결정 (cgroup 인식)
ENTRYPOINT ["java", \
  "-XX:InitialRAMPercentage=25.0", \
  "-XX:MaxRAMPercentage=75.0", \
  "-XX:+ExitOnOutOfMemoryError", \
  "-Djava.security.egd=file:/dev/urandom", \
  "-jar", "application.jar"]
