-- V4__kbchachacha_option_alias.sql
-- KB차차차 상세 페이지의 "장착된 옵션" 표기(2026-12-15 확인) 중, 공통 옵션 카탈로그(V2)와 뜻이 분명히 같은 것만 매핑한다.
-- 뜻이 다를 수 있는 표기(경보 vs 보조, 전방/후방 구분 없음 등)는 매핑하지 않는다.
-- 매핑되지 않은 이름은 수집기가 ingestion.unmapped_option에 쌓으며, 검토 후 새 마이그레이션으로 추가한다.
INSERT INTO market.option_alias (source, source_name, option_id) VALUES
  ('kbchachacha', '내비게이션 (순정)', 'navigation'),
  ('kbchachacha', '어라운드뷰',       'surround_view'),
  ('kbchachacha', '통풍시트',         'vent_front'),
  ('kbchachacha', '열선 스티어링 휠', 'heated_wheel'),
  ('kbchachacha', '헤드업 디스플레이', 'hud'),
  ('kbchachacha', '선루프',           'sunroof');
