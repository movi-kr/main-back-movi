# MOVI Main Backend

MOVI 메인 백엔드 (Spring Boot). 현재는 비즈니스 로직 없이 빌드 · 컨테이너화 · 배포 환경 · 개발 DB 연결 검증용 최소 프로젝트다.

## 버전

| 항목 | 버전 | 선택 근거 |
|---|---|---|
| Java | 21 (Eclipse Temurin 21) | LTS, 요구사항 |
| Spring Boot | 4.2.0 | 2026-12 기준 Spring Initializr 기본 GA 버전, Java 17+ 지원(21 공식 지원) |
| Gradle | 9.9.3 (Wrapper) | Initializr 생성 Wrapper. `gradle-wrapper.jar` SHA-256을 공식 값과 대조함 |

## 의존성

- `spring-boot-starter-webmvc` — Spring Web (내장 Tomcat)
- `spring-boot-starter-actuator` — Health / Probe
- `spring-boot-starter-jdbc` + `org.postgresql:postgresql` — DataSource(HikariCP) / PostgreSQL 드라이버
- `spring-boot-starter-flyway` + `org.flywaydb:flyway-database-postgresql` — DB 마이그레이션 (Boot BOM 기준 Flyway 12.11.0)
- 테스트: `spring-boot-starter-webmvc-test`, `spring-boot-starter-actuator-test`, `spring-boot-starter-jdbc-test`, `spring-boot-testcontainers`, `testcontainers-postgresql`, `junit-platform-launcher`

## 개발 DB 연결 (프로필 `dev`)

| 항목 | 값 |
|---|---|
| 대상 | 기존 PostgreSQL Compose(`movi`)의 `movi-postgres` (18.7) |
| 네트워크 | 외부 네트워크 `movi-backend` (호스트명 `postgres:5432`), DB 포트는 호스트에 공개하지 않음 |
| DB / 계정 | `movi` / `movi_app` (앱 전용, SUPERUSER·CREATEDB·CREATEROLE 없음), Flyway는 `movi_owner` |
| 비밀번호 | Compose secret → `/run/secrets/movi_app_password` → `spring.config.import: configtree:/run/secrets/` |
| 커넥션 풀 | HikariCP `movi-hikari`, 최대 5 / 최소 유휴 1 / 연결 타임아웃 5s |

- 설정 파일: `application.yml`(공통 풀 설정), `application-dev.yml`(접속 정보). Compose에서 `SPRING_PROFILES_ACTIVE=dev`.
- 호스트·포트·DB·계정은 `MOVI_DB_HOST` / `MOVI_DB_PORT` / `MOVI_DB_NAME` / `MOVI_DB_USERNAME`으로 덮어쓸 수 있다 (기본값은 위 표).
- 기동 시 `DatabaseConnectionVerifier`가 실제 DataSource로 `SELECT 1`을 실행하고 결과(DB·계정·서버 버전)만 로그에 남긴다. 실패하면 기동을 중단한다. (`movi.db.startup-check`)
- 비밀값(비밀번호, 전체 JDBC URL)은 저장소·이미지·환경변수·로그에 남기지 않는다.

### 비밀번호 파일

Postgres가 쓰는 원본 `/opt/movi/secrets/movi_app_password`는 `999:0 0400`이라 앱 컨테이너 사용자(uid 10001)가 읽을 수 없다. 앱 전용 사본을 둔다.

```bash
sudo install -o 10001 -g 10001 -m 0400 \
  /opt/movi/secrets/movi_app_password \
  /opt/movi/secrets/movi_app_password_mainback
```

**`movi_app` 비밀번호를 변경하면 위 명령으로 사본도 다시 만든 뒤 `docker compose up -d --force-recreate`로 재기동한다.**

### 검증

```bash
docker logs movi-main-backend 2>&1 | grep 'DB connection check'
# 예) DB connection check OK: SELECT 1 => 1 (database=movi, user=movi_app, server=PostgreSQL 18.7 ...)
```

## DB 스키마 (Flyway)

테이블은 이 저장소의 Flyway 한 곳에서만 만들고 바꾼다. py-back(수집기)을 포함한 다른 서비스는 테이블을 만들지 않는다.

| 스키마 | 용도 | 테이블 |
|---|---|---|
| `market` | 앱 조회용 | `listing`, `listing_price_history`, `listing_photo`, `listing_option`, `listing_inspection`, `inspection_panel`, `option_category`, `option_item`, `option_alias`, `car_model`, `model_alias` |
| `ingestion` | 수집 과정용 | `listing_raw`, `crawl_run`, `crawl_recheck`, `unmapped_option` |

| 마이그레이션 | 내용 |
|---|---|
| `V1__listing_schema.sql` | 테이블 15개와 인덱스 |
| `V2__option_catalog.sql` | 옵션 분류 8개, 공통 옵션 64개 |
| `V3__grants.sql` | 역할별 테이블·시퀀스 권한 |
| `V4__kbchachacha_option_alias.sql` | KB차차차 옵션 표기 → 공통 옵션 매핑 6개 (뜻이 분명히 같은 것만) |
| `V5__listing_fuel_hydrogen.sql` | 연료 값에 수소(`HYDROGEN`) 추가, `listing.fuel` 허용 값을 컬럼 주석으로 기록 |

| 역할 | 접속 주체 | `market` | `ingestion` |
|---|---|---|---|
| `movi_owner` | Flyway (`spring.flyway.user`) | 소유자 (테이블 생성·변경) | 소유자 (테이블 생성·변경) |
| `movi_ingestion` | py-back 수집기 | SELECT·INSERT·UPDATE, `listing_option`·`listing_photo`·`inspection_panel` DELETE | SELECT·INSERT·UPDATE, `listing_raw` DELETE |
| `movi_app` | 이 앱의 DataSource | SELECT | `crawl_recheck` INSERT만 (SELECT가 없으므로 `RETURNING` 불가) |

- 두 스키마는 관리자가 미리 만들고 소유자를 `movi_owner`로 둔다. Flyway는 스키마를 만들지 않는다(`create-schemas: false`).
- 이력 테이블은 `market.flyway_schema_history`.
- 개발 DB에 적용된 마이그레이션은 고치지 않는다(체크섬 검증 실패로 기동이 멈춘다). 바꿀 내용은 새 버전으로 추가한다.
- Flyway 비밀번호: Compose secret `movi_owner_password` → `/run/secrets/movi_owner_password`. 원본 `/opt/movi/secrets/movi_owner_password`를 `10001:10001 0400`으로 둔다(이 컨테이너만 읽으므로 사본 없음).
- 새 테이블을 추가하는 마이그레이션은 같은 파일 안에서 권한도 부여한다(V3는 테이블을 이름으로 나열하며, 기본 권한을 쓰지 않는다).
- 테스트는 운영과 같은 역할·스키마를 `src/test/resources/db/test-roles.sql`로 만들고, Flyway를 `movi_owner`로 실행해 테이블 수·옵션 수·역할별 권한을 검증한다(`FlywayMigrationTests`).

## 차량 목록·상세 API

| Endpoint | 내용 |
|---|---|
| `GET /api/listings` | 판매 중(`ON_SALE`) 매물 목록. 커서 방식, 기본 20건(최대 100). SOLD는 목록·`totalCount`에서 제외 |
| `GET /api/listings/{listingId}` | 매물 상세. 없거나 판매 종료면 404 `{"code":"LISTING_NOT_FOUND"}` |

- 필터: `fuel`(여러 개), `mileageMin/Max`(km), `budgetMin/Max`(만 원, 소수 넷째 자리까지 → 원으로 비교, 예산 조건이 있으면 가격 미확인 제외), `optionIds`(모두 포함), `manufacturer`, `model`(모델명 문자열), `year`, `q`(제조사·모델·트림 부분 일치). 정렬은 기본(id 오름차순)과 `PRICE_ASC`(가격 미확인은 맨 뒤), 같은 값이면 id 오름차순.
- 입력 오류는 400 `{"code":"INVALID_REQUEST","errors":[{"field","code"}]}`. 잘못된 필드를 모두 담는다.
- API 명세(Swagger): UI `/swagger-ui.html`, OpenAPI JSON `/v3/api-docs` (springdoc-openapi, `/api/**`만 문서화). 개발 서버에서는 `http://127.0.0.1:18080/swagger-ui.html`(루프백 전용).
- 미확인 값은 0이 아니라 null: 가격(`status: UNKNOWN`), 상세 미수집 매물의 연료·옵션 수·주요 옵션, 변속기·색상, 사진 `kind`, 사고 횟수, 수리 부위가 수집되지 않은 성능점검(`status`·`exteriorRepairCount`·`panels`).
- 결정 필요(TODO): 주요 옵션 기준(지금은 임시 4개 고정), 기본 등록순 기준(지금은 id 순), 상세 미수집 매물 처리, 공통 모델 ID 필터, 성능점검 AVAILABLE/NONE 판단, 오류 코드 이름, `size` 상한, 운영 환경 Swagger 공개 여부.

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

테스트는 Testcontainers로 임시 PostgreSQL(`postgres:18.7-bookworm`)을 띄워 실행하므로 Docker가 필요하다. 개발 DB·비밀값은 사용하지 않는다.

호스트에 JDK가 없으면 Docker의 JDK 21 컨테이너로 실행한다. (Docker 소켓 연결 필요)

```bash
docker run --rm -u "$(id -u):$(id -g)" --group-add "$(getent group docker | cut -d: -f3)" --network host \
  -e HOME=/tmp -e GRADLE_USER_HOME=/gradle-home \
  -e TESTCONTAINERS_HOST_OVERRIDE=localhost -e TESTCONTAINERS_RYUK_DISABLED=true \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -v ~/.gradle:/gradle-home -v "$PWD":/workspace -w /workspace \
  eclipse-temurin:21-jdk-noble ./gradlew --no-daemon clean build
```

JDK 21이 설치되어 있으면 `./gradlew clean build`.

## 배포 (MOVI VM)

Compose 프로젝트 `movi-main-backend`. 기존 PostgreSQL(`movi`), Beszel(`movi-monitoring`) Compose와 분리되어 있고, PostgreSQL 쪽 네트워크 `movi-backend`에는 외부 네트워크로 참여만 한다. (생성·삭제는 `movi` 프로젝트 담당)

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
# 6) DB 연결 확인
docker logs movi-main-backend 2>&1 | grep 'DB connection check'
```

- `/actuator/health`(전체)에는 DB 상태가 포함되어 DB 장애 시 `DOWN`이 된다. Docker HEALTHCHECK가 보는 `readiness`에는 DB를 넣지 않았다. (DB 일시 장애로 앱 컨테이너가 unhealthy 처리되지 않도록)

## 컨테이너 구성 요약

- 멀티 스테이지 빌드: JDK로 `bootJar` 빌드 → JRE 런타임에 layered jar만 복사
- 실행 사용자: `movi` (uid/gid 10001, non-root), 루트 파일시스템 읽기 전용, `/tmp`만 tmpfs
- `cap_drop: ALL`, `no-new-privileges`, `mem_limit: 512m`, `cpus: 1.0`, `pids_limit: 256`
- JVM: `-XX:MaxRAMPercentage=75` (512MiB 제한에서 최대 힙 384MiB), `-XX:+ExitOnOutOfMemoryError`
- 포트: `127.0.0.1:18080 → 8080` (외부 인터페이스 미노출)
- HEALTHCHECK: `curl -fsS http://127.0.0.1:8080/actuator/health/readiness`, interval 30s, retries 3, start_period 60s
- 로그: json-file, 10MB × 3

주의: `restart: unless-stopped`는 **프로세스가 종료됐을 때만** 재시작한다. 컨테이너가 `unhealthy`가 되어도 Docker/Compose가 자동으로 재시작하지 않는다. (`-XX:+ExitOnOutOfMemoryError`로 OOM 시에는 프로세스가 종료되어 재시작된다.)
