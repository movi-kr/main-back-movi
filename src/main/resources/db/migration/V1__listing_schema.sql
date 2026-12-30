-- V1__listing_schema.sql
-- D05 작업 2 + 변경 사항(2026-12-15): public 대신 market(앱 조회용), ingestion(수집 과정용) 스키마에 생성.
-- 두 스키마는 관리자가 미리 만들고 소유자를 movi_owner로 둔다. (Flyway는 스키마를 만들지 않음)

-- ── market: 앱 조회용 ─────────────────────────────────────────
CREATE TABLE market.car_model (
  id            SERIAL PRIMARY KEY,
  manufacturer  VARCHAR(50)  NOT NULL,
  model_name    VARCHAR(100) NOT NULL,
  generation    VARCHAR(50),
  UNIQUE (manufacturer, model_name, generation)
);
CREATE TABLE market.model_alias (
  source      VARCHAR(20)  NOT NULL,
  source_name VARCHAR(150) NOT NULL,
  model_id    INTEGER NOT NULL REFERENCES market.car_model(id),
  PRIMARY KEY (source, source_name)
);

CREATE TABLE market.listing (
  id                BIGSERIAL PRIMARY KEY,
  source            VARCHAR(20)  NOT NULL,      -- kbchachacha / kcar / encar
  source_key        VARCHAR(50)  NOT NULL,      -- 사이트 매물 번호
  source_url        TEXT,
  model_id          INTEGER REFERENCES market.car_model(id),
  manufacturer      VARCHAR(50)  NOT NULL,
  model_name        VARCHAR(100) NOT NULL,
  trim_name         VARCHAR(150),
  model_year        SMALLINT,
  mileage_km        INTEGER,
  fuel              VARCHAR(10),                -- GASOLINE/DIESEL/HYBRID/EV/LPG
  transmission      VARCHAR(10),                -- AUTO/MANUAL
  color             VARCHAR(30),
  price_won         BIGINT,                     -- NULL = 가격 미확인 (0 금지)
  sale_status       VARCHAR(10) NOT NULL DEFAULT 'UNKNOWN', -- ON_SALE/SOLD/UNKNOWN
  thumbnail_url     TEXT,
  version           INTEGER NOT NULL DEFAULT 1,
  source_checked_at TIMESTAMPTZ,
  detail_fetched_at TIMESTAMPTZ,                -- 상세 수집 시각, NULL = 아직 안 함
  missing_count     SMALLINT NOT NULL DEFAULT 0,-- 연속 목록 누락 횟수
  refresh_failed    BOOLEAN NOT NULL DEFAULT FALSE,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (source, source_key)
);
CREATE INDEX idx_listing_search ON market.listing (sale_status, fuel, price_won, id);
CREATE INDEX idx_listing_model  ON market.listing (manufacturer, model_name, model_year);
CREATE INDEX idx_listing_detail ON market.listing (source, detail_fetched_at);

CREATE TABLE market.listing_price_history (
  id          BIGSERIAL PRIMARY KEY,
  listing_id  BIGINT NOT NULL REFERENCES market.listing(id),
  price_won   BIGINT,
  checked_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_price_history ON market.listing_price_history (listing_id, checked_at DESC);

CREATE TABLE market.listing_photo (
  id          BIGSERIAL PRIMARY KEY,
  listing_id  BIGINT NOT NULL REFERENCES market.listing(id),
  url         TEXT NOT NULL,
  kind        VARCHAR(20),
  sort_order  SMALLINT NOT NULL
);
CREATE INDEX idx_listing_photo ON market.listing_photo (listing_id, sort_order);

CREATE TABLE market.option_category (
  id          VARCHAR(20) PRIMARY KEY,
  name        VARCHAR(30) NOT NULL,
  sort_order  SMALLINT NOT NULL
);
CREATE TABLE market.option_item (
  id          VARCHAR(40) PRIMARY KEY,
  category_id VARCHAR(20) NOT NULL REFERENCES market.option_category(id),
  name        VARCHAR(50) NOT NULL,
  sort_order  SMALLINT NOT NULL
);
CREATE TABLE market.option_alias (
  source      VARCHAR(20)  NOT NULL,
  source_name VARCHAR(100) NOT NULL,
  option_id   VARCHAR(40)  NOT NULL REFERENCES market.option_item(id),
  PRIMARY KEY (source, source_name)
);
CREATE TABLE market.listing_option (
  listing_id  BIGINT NOT NULL REFERENCES market.listing(id),
  option_id   VARCHAR(40) NOT NULL REFERENCES market.option_item(id),
  PRIMARY KEY (listing_id, option_id)
);
CREATE INDEX idx_listing_option ON market.listing_option (option_id, listing_id);

CREATE TABLE market.listing_inspection (
  listing_id         BIGINT PRIMARY KEY REFERENCES market.listing(id),
  frame_status       VARCHAR(10),   -- NORMAL/ABNORMAL, NULL=미확인
  accident_count     SMALLINT,      -- NULL=미확인
  my_damage_count    SMALLINT,
  other_damage_count SMALLINT,
  inspected_at       DATE
);
CREATE TABLE market.inspection_panel (
  id          BIGSERIAL PRIMARY KEY,
  listing_id  BIGINT NOT NULL REFERENCES market.listing(id),
  part_code   VARCHAR(30) NOT NULL,
  part_name   VARCHAR(30) NOT NULL,
  repair_type VARCHAR(15) NOT NULL, -- EXCHANGE / SHEET_METAL
  description TEXT
);

-- ── ingestion: 수집 과정용 ────────────────────────────────────
CREATE TABLE ingestion.listing_raw (
  source      VARCHAR(20) NOT NULL,
  source_key  VARCHAR(50) NOT NULL,
  kind        VARCHAR(10) NOT NULL, -- LIST / DETAIL
  payload     JSONB NOT NULL,       -- HTML은 {"html": "..."}
  fetched_at  TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (source, source_key, kind)
);
CREATE TABLE ingestion.crawl_run (
  id            BIGSERIAL PRIMARY KEY,
  source        VARCHAR(20) NOT NULL,
  started_at    TIMESTAMPTZ NOT NULL,
  finished_at   TIMESTAMPTZ,
  status        VARCHAR(10) NOT NULL, -- running/success/partial/failed
  list_count    INTEGER,
  detail_count  INTEGER,
  new_count     INTEGER,
  sold_count    INTEGER,
  error_count   INTEGER,
  stop_reason   TEXT
);
CREATE TABLE ingestion.crawl_recheck (
  id           BIGSERIAL PRIMARY KEY,
  listing_id   BIGINT NOT NULL REFERENCES market.listing(id),
  requested_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  processed_at TIMESTAMPTZ,
  result       VARCHAR(10)
);
CREATE UNIQUE INDEX uq_recheck_pending ON ingestion.crawl_recheck (listing_id) WHERE processed_at IS NULL;
CREATE TABLE ingestion.unmapped_option (
  source      VARCHAR(20)  NOT NULL,
  source_name VARCHAR(100) NOT NULL,
  seen_count  INTEGER NOT NULL DEFAULT 1,
  first_seen  TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (source, source_name)
);
