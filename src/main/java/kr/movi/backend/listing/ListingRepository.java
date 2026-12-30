package kr.movi.backend.listing;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * market 스키마 매물 조회 (movi_app: SELECT만).
 * <p>
 * 앱에 보여주는 매물은 {@code sale_status = 'ON_SALE'}만이다. SOLD는 목록·건수·상세 모두에서 제외한다.
 */
@Repository
class ListingRepository {

	private static final String ON_SALE = "ON_SALE";

	private final NamedParameterJdbcTemplate jdbc;

	ListingRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	// ── 목록 ────────────────────────────────────────────────────

	List<SummaryRow> search(ListingSearchCriteria c, int limit) {
		MapSqlParameterSource params = new MapSqlParameterSource();
		StringBuilder where = filters(c, params);
		appendCursor(c, where, params);
		String order = (c.sort() == ListingSort.PRICE_ASC) ? "l.price_won ASC NULLS LAST, l.id ASC" : "l.id ASC";
		params.addValue("limit", limit);
		String sql = """
				SELECT l.id, l.version, l.manufacturer, l.model_name, l.trim_name, l.model_year, l.mileage_km, l.fuel,
				       l.price_won, l.sale_status, l.thumbnail_url, l.detail_fetched_at IS NOT NULL AS detail_fetched,
				       (SELECT count(*) FROM market.listing_option o WHERE o.listing_id = l.id) AS option_count
				FROM market.listing l
				WHERE %s
				ORDER BY %s
				LIMIT :limit""".formatted(where, order);
		return this.jdbc.query(sql, params, (rs, i) -> new SummaryRow(rs.getLong("id"), rs.getInt("version"),
				rs.getString("manufacturer"), rs.getString("model_name"), rs.getString("trim_name"),
				integer(rs, "model_year"), integer(rs, "mileage_km"), rs.getString("fuel"), rs.getObject("price_won", Long.class),
				rs.getString("sale_status"), rs.getString("thumbnail_url"), rs.getBoolean("detail_fetched"),
				rs.getInt("option_count")));
	}

	long count(ListingSearchCriteria c) {
		MapSqlParameterSource params = new MapSqlParameterSource();
		StringBuilder where = filters(c, params);
		Long count = this.jdbc.queryForObject("SELECT count(*) FROM market.listing l WHERE " + where, params,
				Long.class);
		return (count != null) ? count : 0;
	}

	/** 매물별로 가진 옵션 중 {@code optionIds}에 든 것: listingId → (optionId → 이름). */
	Map<Long, Map<String, String>> optionNames(Collection<Long> listingIds, List<String> optionIds) {
		Map<Long, Map<String, String>> result = new LinkedHashMap<>();
		if (listingIds.isEmpty() || optionIds.isEmpty()) {
			return result;
		}
		this.jdbc.query("""
				SELECT o.listing_id, o.option_id, i.name
				FROM market.listing_option o JOIN market.option_item i ON i.id = o.option_id
				WHERE o.listing_id IN (:ids) AND o.option_id IN (:optionIds)""",
				new MapSqlParameterSource("ids", listingIds).addValue("optionIds", optionIds),
				(ResultSet rs) -> {
					result.computeIfAbsent(rs.getLong("listing_id"), (k) -> new LinkedHashMap<>())
						.put(rs.getString("option_id"), rs.getString("name"));
				});
		return result;
	}

	/** 주어진 ID 중 공통 옵션 카탈로그에 있는 것. */
	Set<String> existingOptionIds(List<String> optionIds) {
		if (optionIds.isEmpty()) {
			return Set.of();
		}
		return new HashSet<>(this.jdbc.queryForList("SELECT id FROM market.option_item WHERE id IN (:ids)",
				new MapSqlParameterSource("ids", optionIds), String.class));
	}

	private static StringBuilder filters(ListingSearchCriteria c, MapSqlParameterSource params) {
		StringBuilder where = new StringBuilder("l.sale_status = :onSale");
		params.addValue("onSale", ON_SALE);
		if (!c.fuels().isEmpty()) {
			where.append(" AND l.fuel IN (:fuels)");
			params.addValue("fuels", c.fuels());
		}
		if (c.mileageMin() != null) {
			where.append(" AND l.mileage_km >= :mileageMin");
			params.addValue("mileageMin", c.mileageMin());
		}
		if (c.mileageMax() != null) {
			where.append(" AND l.mileage_km <= :mileageMax");
			params.addValue("mileageMax", c.mileageMax());
		}
		if (c.hasBudget()) {
			where.append(" AND l.price_won IS NOT NULL");
		}
		if (c.budgetMinWon() != null) {
			where.append(" AND l.price_won >= :budgetMin");
			params.addValue("budgetMin", c.budgetMinWon());
		}
		if (c.budgetMaxWon() != null) {
			where.append(" AND l.price_won <= :budgetMax");
			params.addValue("budgetMax", c.budgetMaxWon());
		}
		if (!c.optionIds().isEmpty()) {
			// 지정한 옵션을 모두 가진 매물만 ((listing_id, option_id)가 PK라 중복 없음)
			where.append(" AND l.id IN (SELECT o.listing_id FROM market.listing_option o"
					+ " WHERE o.option_id IN (:optionIds) GROUP BY o.listing_id HAVING count(*) = :optionIdCount)");
			params.addValue("optionIds", c.optionIds());
			params.addValue("optionIdCount", c.optionIds().size());
		}
		if (c.manufacturer() != null) {
			where.append(" AND l.manufacturer = :manufacturer");
			params.addValue("manufacturer", c.manufacturer());
		}
		if (c.model() != null) {
			// TODO(결정 필요): 공통 모델 ID(car_model·model_alias) 데이터가 들어오면 model_id로 거른다. 지금은 모델명 문자열 일치.
			where.append(" AND l.model_name = :model");
			params.addValue("model", c.model());
		}
		if (c.year() != null) {
			where.append(" AND l.model_year = :year");
			params.addValue("year", c.year());
		}
		if (c.q() != null) {
			where.append(" AND concat_ws(' ', l.manufacturer, l.model_name, l.trim_name) ILIKE :q ESCAPE '\\'");
			params.addValue("q", "%" + escapeLike(c.q()) + "%");
		}
		return where;
	}

	private static void appendCursor(ListingSearchCriteria c, StringBuilder where, MapSqlParameterSource params) {
		ListingCursor cursor = c.cursor();
		if (cursor == null) {
			return;
		}
		params.addValue("cursorId", cursor.id());
		if (c.sort() == ListingSort.DEFAULT) {
			where.append(" AND l.id > :cursorId");
		}
		else if (cursor.priceWon() == null) {
			// 가격 미확인 구간(맨 뒤)에 들어온 뒤: 미확인 매물끼리 id 순
			where.append(" AND l.price_won IS NULL AND l.id > :cursorId");
		}
		else {
			where.append(" AND (l.price_won > :cursorPrice OR (l.price_won = :cursorPrice AND l.id > :cursorId)"
					+ " OR l.price_won IS NULL)");
			params.addValue("cursorPrice", cursor.priceWon());
		}
	}

	private static String escapeLike(String value) {
		return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	// ── 상세 ────────────────────────────────────────────────────

	DetailRow findOnSale(long id) {
		List<DetailRow> rows = this.jdbc.query("""
				SELECT l.id, l.version, l.source, l.source_url, l.source_checked_at, l.refresh_failed,
				       l.manufacturer, l.model_name, l.trim_name, l.model_year, l.mileage_km, l.fuel, l.transmission,
				       l.color, l.price_won, l.sale_status, l.detail_fetched_at IS NOT NULL AS detail_fetched,
				       i.listing_id IS NOT NULL AS has_inspection, i.frame_status, i.accident_count,
				       i.my_damage_count, i.other_damage_count
				FROM market.listing l LEFT JOIN market.listing_inspection i ON i.listing_id = l.id
				WHERE l.id = :id AND l.sale_status = :onSale""",
				new MapSqlParameterSource("id", id).addValue("onSale", ON_SALE),
				(rs, i) -> new DetailRow(rs.getLong("id"), rs.getInt("version"), rs.getString("source"),
						rs.getString("source_url"), rs.getObject("source_checked_at", OffsetDateTime.class),
						rs.getBoolean("refresh_failed"), rs.getString("manufacturer"), rs.getString("model_name"),
						rs.getString("trim_name"), integer(rs, "model_year"), integer(rs, "mileage_km"),
						rs.getString("fuel"), rs.getString("transmission"), rs.getString("color"),
						rs.getObject("price_won", Long.class), rs.getString("sale_status"),
						rs.getBoolean("detail_fetched"), rs.getBoolean("has_inspection"), rs.getString("frame_status"),
						integer(rs, "accident_count"), integer(rs, "my_damage_count"),
						integer(rs, "other_damage_count")));
		return rows.isEmpty() ? null : rows.get(0);
	}

	/** 가격 이력 최근 2건 (최신 먼저). */
	List<PricePoint> latestPrices(long id) {
		return this.jdbc.query("""
				SELECT price_won, checked_at FROM market.listing_price_history
				WHERE listing_id = :id ORDER BY checked_at DESC, id DESC LIMIT 2""",
				new MapSqlParameterSource("id", id), (rs, i) -> new PricePoint(rs.getObject("price_won", Long.class),
						rs.getObject("checked_at", OffsetDateTime.class)));
	}

	List<ListingDetailResponse.Photo> photos(long id) {
		return this.jdbc.query("""
				SELECT url, kind, sort_order FROM market.listing_photo
				WHERE listing_id = :id ORDER BY sort_order, id""", new MapSqlParameterSource("id", id),
				(rs, i) -> new ListingDetailResponse.Photo(rs.getString("url"), rs.getString("kind"),
						rs.getInt("sort_order")));
	}

	/** 매물 옵션을 분류 순서·항목 순서대로 묶는다. */
	List<ListingDetailResponse.Category> optionCategories(long id) {
		Map<String, CategoryBuilder> categories = new LinkedHashMap<>();
		this.jdbc.query("""
				SELECT c.id AS category_id, c.name AS category_name, i.id AS option_id, i.name AS option_name
				FROM market.listing_option o
				JOIN market.option_item i ON i.id = o.option_id
				JOIN market.option_category c ON c.id = i.category_id
				WHERE o.listing_id = :id
				ORDER BY c.sort_order, i.sort_order""", new MapSqlParameterSource("id", id), (ResultSet rs) -> {
			categories
				.computeIfAbsent(rs.getString("category_id"),
						(k) -> new CategoryBuilder(k, getString(rs, "category_name")))
				.items()
				.add(new ListingDetailResponse.Item(rs.getString("option_id"), rs.getString("option_name")));
		});
		return categories.values()
			.stream()
			.map((b) -> new ListingDetailResponse.Category(b.id(), b.name(), List.copyOf(b.items())))
			.toList();
	}

	List<ListingDetailResponse.Panel> panels(long id) {
		return this.jdbc.query("""
				SELECT part_code, part_name, repair_type, description FROM market.inspection_panel
				WHERE listing_id = :id ORDER BY id""", new MapSqlParameterSource("id", id),
				(rs, i) -> new ListingDetailResponse.Panel(rs.getString("part_code"), rs.getString("part_name"),
						rs.getString("repair_type"), rs.getString("description")));
	}

	private static Integer integer(ResultSet rs, String column) throws SQLException {
		return rs.getObject(column, Integer.class);
	}

	private static String getString(ResultSet rs, String column) {
		try {
			return rs.getString(column);
		}
		catch (SQLException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private record CategoryBuilder(String id, String name, List<ListingDetailResponse.Item> items) {

		CategoryBuilder(String id, String name) {
			this(id, name, new ArrayList<>());
		}

	}

	record SummaryRow(long id, int version, String manufacturer, String modelName, String trimName, Integer modelYear,
			Integer mileageKm, String fuel, Long priceWon, String saleStatus, String thumbnailUrl,
			boolean detailFetched, int optionCount) {
	}

	record DetailRow(long id, int version, String source, String sourceUrl, OffsetDateTime checkedAt,
			boolean refreshFailed, String manufacturer, String modelName, String trimName, Integer modelYear,
			Integer mileageKm, String fuel, String transmission, String color, Long priceWon, String saleStatus,
			boolean detailFetched, boolean hasInspection, String frameStatus, Integer accidentCount,
			Integer myDamageCount, Integer otherDamageCount) {
	}

	record PricePoint(Long priceWon, OffsetDateTime checkedAt) {
	}

}
