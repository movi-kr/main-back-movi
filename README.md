# MOVI Main Backend

MOVI 메인 백엔드 (Spring Boot). 현재는 비즈니스 로직 없이 빌드 · 컨테이너화 · 배포 환경 검증용 최소 프로젝트다.

## 버전

| 항목 | 버전 | 선택 근거 |
|---|---|---|
| Java | 21 (Eclipse Temurin 21) | LTS, 요구사항 |
| Spring Boot | 4.2.0 | 2026-12 기준 Spring Initializr 기본 GA 버전, Java 17+ 지원(21 공식 지원) |
| Gradle | 9.9.3 (Wrapper) | Initializr 생성 Wrapper. `gradle-wrapper.jar` SHA-256을 공식 값과 대조함 |

## 의존성

- `spring-boot-starter-webmvc` — Spring Web (내장 Tomcat)
- `spring-boot-starter-actuator` — Health / Probe
- 테스트: `spring-boot-starter-webmvc-test`, `spring-boot-starter-actuator-test`, `junit-platform-launcher`

## Health Check

| Endpoint | 용도 |
|---|---|
| `GET /actuator/health` | 전체 상태 |
| `GET /actuator/health/liveness` | Liveness probe |
| `GET /actuator/health/readiness` | Readiness probe (Docker HEALTHCHECK 대상) |

- HTTP로는 `health`만 노출, `/actuator` 목록 페이지 비활성화
- `show-details: never`, `show-components: never` — 상세 정보 비노출
- 관리 포트를 따로 두지 않음 (애플리케이션 포트 8080 공용)

## 로컬 빌드 / 테스트

호스트에 JDK가 없으면 Docker의 JDK 21 컨테이너로 실행한다.

```bash
docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e GRADLE_USER_HOME=/gradle-home \
  -v ~/.gradle:/gradle-home -v "$PWD":/workspace -w /workspace \
  eclipse-temurin:21-jdk-noble ./gradlew --no-daemon clean build
```

JDK 21이 설치되어 있으면 `./gradlew clean build`.

## 배포 (MOVI VM)

Compose 프로젝트 `movi-main-backend`. 기존 PostgreSQL(`movi`), Beszel(`movi-monitoring`) Compose와 분리되어 있고 DB 네트워크에는 연결하지 않는다.

```bash
# 1) 테스트 (위 명령)
# 2) 이미지 빌드
docker compose build
# 3) 실행
docker compose up -d
# 4) 상태 확인
docker compose ps
docker inspect -f '{{.State.Health.Status}}' movi-main-backend
# 5) Health 확인 (호스트 루프백 전용)
curl -s http://127.0.0.1:18080/actuator/health/readiness
```

## 컨테이너 구성 요약

- 멀티 스테이지 빌드: JDK로 `bootJar` 빌드 → JRE 런타임에 layered jar만 복사
- 실행 사용자: `movi` (uid/gid 10001, non-root), 루트 파일시스템 읽기 전용, `/tmp`만 tmpfs
- `cap_drop: ALL`, `no-new-privileges`, `mem_limit: 512m`, `cpus: 1.0`, `pids_limit: 256`
- JVM: `-XX:MaxRAMPercentage=75` (512MiB 제한에서 최대 힙 384MiB), `-XX:+ExitOnOutOfMemoryError`
- 포트: `127.0.0.1:18080 → 8080` (외부 인터페이스 미노출)
- HEALTHCHECK: `curl -fsS http://127.0.0.1:8080/actuator/health/readiness`, interval 30s, retries 3, start_period 60s
- 로그: json-file, 10MB × 3

주의: `restart: unless-stopped`는 **프로세스가 종료됐을 때만** 재시작한다. 컨테이너가 `unhealthy`가 되어도 Docker/Compose가 자동으로 재시작하지 않는다. (`-XX:+ExitOnOutOfMemoryError`로 OOM 시에는 프로세스가 종료되어 재시작된다.)
