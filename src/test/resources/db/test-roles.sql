-- 테스트 전용: 운영 DB의 작업 1(관리자 SQL)과 같은 역할·스키마 구성을 Testcontainers DB에 만든다.
-- 비밀번호는 테스트 컨테이너 안에서만 쓰는 고정값이다. (운영 비밀값 아님)
CREATE ROLE movi_owner     LOGIN PASSWORD 'test-owner'     NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE movi_ingestion LOGIN PASSWORD 'test-ingestion' NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
CREATE ROLE movi_app       LOGIN PASSWORD 'test-app'       NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA market    AUTHORIZATION movi_owner;
CREATE SCHEMA ingestion AUTHORIZATION movi_owner;
REVOKE ALL ON SCHEMA market, ingestion FROM PUBLIC;
