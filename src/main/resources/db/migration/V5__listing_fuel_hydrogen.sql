-- V5__listing_fuel_hydrogen.sql
-- 연료 값에 수소차(HYDROGEN)를 추가한다(2026-12-29). fuel 컬럼에는 CHECK 제약이 없어 구조는 그대로다.
-- V1은 이미 개발 DB에 적용되어 주석만 고쳐도 체크섬 검증이 실패하므로, 허용 값을 컬럼 주석으로 남긴다.
COMMENT ON COLUMN market.listing.fuel IS 'GASOLINE/DIESEL/HYBRID/EV/LPG/HYDROGEN, NULL = 미확인';
