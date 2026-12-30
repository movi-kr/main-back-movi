-- V3__grants.sql
-- D05 변경 사항(2026-12-15)의 권한 표. Flyway(movi_owner, 두 스키마의 소유자)가 부여한다.
-- 테이블을 이름으로 나열한다(ALL TABLES 미사용): flyway_schema_history 같은 관리 테이블에 권한이 번지지 않게 하기 위함.
-- 새 테이블을 추가하는 마이그레이션은 같은 파일 안에서 권한도 함께 부여한다.

-- ── 스키마 사용 ──────────────────────────────────────────────
GRANT USAGE ON SCHEMA ingestion, market TO movi_ingestion, movi_app;

-- ── movi_ingestion (py-back 수집기) ───────────────────────────
-- ingestion: 모든 테이블 SELECT·INSERT·UPDATE, listing_raw만 DELETE
GRANT SELECT, INSERT, UPDATE ON
  ingestion.listing_raw, ingestion.crawl_run, ingestion.crawl_recheck, ingestion.unmapped_option
  TO movi_ingestion;
GRANT DELETE ON ingestion.listing_raw TO movi_ingestion;

-- market: SELECT·INSERT·UPDATE, 상세 재수집 시 통째로 교체하는 하위 테이블 3개만 DELETE
GRANT SELECT, INSERT, UPDATE ON
  market.car_model, market.model_alias, market.listing, market.listing_price_history,
  market.listing_photo, market.option_category, market.option_item, market.option_alias,
  market.listing_option, market.listing_inspection, market.inspection_panel
  TO movi_ingestion;
GRANT DELETE ON market.listing_option, market.listing_photo, market.inspection_panel TO movi_ingestion;

-- 시퀀스 (BIGSERIAL/SERIAL INSERT에 필요)
GRANT USAGE ON SEQUENCE
  ingestion.crawl_run_id_seq, ingestion.crawl_recheck_id_seq,
  market.car_model_id_seq, market.listing_id_seq, market.listing_price_history_id_seq,
  market.listing_photo_id_seq, market.inspection_panel_id_seq
  TO movi_ingestion;

-- ── movi_app (main-back) ─────────────────────────────────────
-- market: SELECT만
GRANT SELECT ON
  market.car_model, market.model_alias, market.listing, market.listing_price_history,
  market.listing_photo, market.option_category, market.option_item, market.option_alias,
  market.listing_option, market.listing_inspection, market.inspection_panel
  TO movi_app;
-- ingestion: crawl_recheck INSERT만 (+ 시퀀스)
GRANT INSERT ON ingestion.crawl_recheck TO movi_app;
GRANT USAGE ON SEQUENCE ingestion.crawl_recheck_id_seq TO movi_app;
