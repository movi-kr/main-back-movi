package kr.movi.backend.listing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import kr.movi.backend.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * GET /api/listings, GET /api/listings/{listingId}: 실제 스키마(V1~V5)에 매물을 넣고 HTTP 응답을 검증한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ListingApiTests {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private static final OffsetDateTime T0 = OffsetDateTime.parse("2026-12-20T10:00:00Z");

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	/** 아반떼: 가격 1,500만(1,600만에서 인하), 옵션 3개, 사진 2장, 성능점검(골격 정상, 보험 0/0). */
	private long avante;

	/** EV5: 전기, 4,000만, 옵션 4개, 수리 부위 1건, 성능점검 행 없음. */
	private long ev5;

	/** K5: LPG, 가격 미확인, 상세 수집됨(옵션 없음). */
	private long k5;

	/** 그랜저: 2,500만, 상세 미수집(연료·옵션 미확인). */
	private long grandeur;

	/** 넥쏘: 수소, 1,500만 (아반떼와 가격 같음). */
	private long nexo;

	/** 판매 종료 매물. */
	private long sold;

	@BeforeEach
	void seed() {
		this.jdbc.execute("""
				DELETE FROM market.listing_option; DELETE FROM market.listing_photo; DELETE FROM market.inspection_panel;
				DELETE FROM market.listing_inspection; DELETE FROM market.listing_price_history;
				DELETE FROM ingestion.crawl_recheck; DELETE FROM market.listing""");

		this.avante = listing("1001", "현대", "아반떼", "1.6 모던", 2021, 30000, "GASOLINE", 15_000_000L, "ON_SALE", true);
		this.ev5 = listing("1002", "기아", "EV5", "롱레인지 어스", 2024, 5000, "EV", 40_000_000L, "ON_SALE", true);
		this.k5 = listing("1003", "기아", "K5", "LPi 프레스티지", 2020, 80000, "LPG", null, "ON_SALE", true);
		this.grandeur = listing("1004", "현대", "그랜저", null, 2022, 20000, null, 25_000_000L, "ON_SALE", false);
		this.nexo = listing("1005", "현대", "넥쏘", "모던", 2023, 9000, "HYDROGEN", 15_000_000L, "ON_SALE", true);
		this.sold = listing("1006", "현대", "아반떼", "1.6 스마트", 2019, 60000, "GASOLINE", 9_000_000L, "SOLD", true);

		price(this.avante, 16_000_000L, T0);
		price(this.avante, 15_000_000L, T0.plusDays(2));
		price(this.ev5, 40_000_000L, T0);
		options(this.avante, "smart_key", "navigation", "sunroof");
		options(this.ev5, "vent_front", "seat_heat", "smart_key", "navigation");
		options(this.nexo, "rear_camera");
		this.jdbc.update("INSERT INTO market.listing_photo (listing_id, url, sort_order) VALUES (?, ?, 2), (?, ?, 1)",
				this.avante, "https://img.example/a2.jpg", this.avante, "https://img.example/a1.jpg");
		this.jdbc.update("""
				INSERT INTO market.listing_inspection (listing_id, frame_status, my_damage_count, other_damage_count)
				VALUES (?, 'NORMAL', 0, 0)""", this.avante);
		this.jdbc.update("""
				INSERT INTO market.inspection_panel (listing_id, part_code, part_name, repair_type, description)
				VALUES (?, 'FRONT_FENDER_LEFT', '앞 펜더(좌)', 'EXCHANGE', NULL)""", this.ev5);
	}

	// ── 목록 ────────────────────────────────────────────────────

	@Test
	void listsOnSaleListingsInIdOrderWithoutSold() throws Exception {
		JsonNode body = ok(get("/api/listings"));

		assertThat(ids(body)).containsExactly(this.avante, this.ev5, this.k5, this.grandeur, this.nexo);
		assertThat(body.get("totalCount").asLong()).isEqualTo(5);
		assertThat(body.get("hasNext").asBoolean()).isFalse();
		assertThat(body.get("nextCursor").isNull()).isTrue();

		JsonNode avante = body.get("items").get(0);
		assertThat(avante.get("version").asInt()).isEqualTo(1);
		assertThat(avante.get("manufacturer").asString()).isEqualTo("현대");
		assertThat(avante.get("modelName").asString()).isEqualTo("아반떼");
		assertThat(avante.get("price").get("amountWon").asLong()).isEqualTo(15_000_000L);
		assertThat(avante.get("price").get("status").asString()).isEqualTo("CONFIRMED");
		assertThat(avante.get("saleStatus").asString()).isEqualTo("ON_SALE");
		assertThat(strings(avante.get("mainOptions"))).containsExactly("내비게이션", "선루프");
		assertThat(avante.get("optionCount").asInt()).isEqualTo(3);

		// EV5: 주요 옵션은 정해 둔 순서대로 (내비게이션, 서라운드 뷰, 앞좌석 통풍 시트, 선루프), 가진 것만
		assertThat(strings(body.get("items").get(1).get("mainOptions"))).containsExactly("내비게이션", "앞좌석 통풍 시트");

		// K5: 가격 미확인은 null + UNKNOWN, 상세를 받았고 옵션이 없으면 0과 []
		JsonNode k5 = body.get("items").get(2);
		assertThat(k5.get("price").get("amountWon").isNull()).isTrue();
		assertThat(k5.get("price").get("status").asString()).isEqualTo("UNKNOWN");
		assertThat(k5.get("optionCount").asInt()).isZero();
		assertThat(k5.get("mainOptions").size()).isZero();

		// 그랜저: 상세 미수집이라 연료·옵션 미확인 → null (0이 아님)
		JsonNode grandeur = body.get("items").get(3);
		assertThat(grandeur.has("fuel") && grandeur.get("fuel").isNull()).isTrue();
		assertThat(grandeur.get("optionCount").isNull()).isTrue();
		assertThat(grandeur.get("mainOptions").isNull()).isTrue();
		assertThat(grandeur.get("trimName").isNull()).isTrue();
	}

	@Test
	void pagesWithCursorUntilLastPage() throws Exception {
		assertThat(walk(() -> get("/api/listings").param("size", "2"), 3)).containsExactly(this.avante, this.ev5, this.k5,
				this.grandeur, this.nexo);
	}

	@Test
	void priceAscendingPutsUnknownPriceLastAndBreaksTiesById() throws Exception {
		List<Long> all = ids(ok(get("/api/listings").param("sort", "PRICE_ASC")));
		assertThat(all).containsExactly(this.avante, this.nexo, this.grandeur, this.ev5, this.k5);

		// 페이지를 나눠도 같은 순서 (같은 가격 구간, 가격 미확인 구간 경계 포함)
		assertThat(walk(() -> get("/api/listings").param("sort", "PRICE_ASC").param("size", "1"), 5)).isEqualTo(all);
		assertThat(walk(() -> get("/api/listings").param("sort", "PRICE_ASC").param("size", "2"), 3)).isEqualTo(all);
	}

	@Test
	void filtersByFuelMileageAndModel() throws Exception {
		assertThat(ids(ok(get("/api/listings").param("fuel", "EV", "HYDROGEN")))).containsExactly(this.ev5,
				this.nexo);
		assertThat(ids(ok(get("/api/listings").param("fuel", "EV,LPG")))).containsExactly(this.ev5, this.k5);
		assertThat(ids(ok(get("/api/listings").param("mileageMin", "9000").param("mileageMax", "30000"))))
			.containsExactly(this.avante, this.grandeur, this.nexo);
		assertThat(ids(ok(get("/api/listings").param("manufacturer", "기아").param("model", "EV5").param("year",
				"2024"))))
			.containsExactly(this.ev5);
		assertThat(ok(get("/api/listings").param("fuel", "EV")).get("totalCount").asLong()).isEqualTo(1);
	}

	@Test
	void budgetIsInTenThousandWonAndExcludesUnknownPrice() throws Exception {
		// 1500만 원 = 15,000,000원 (경계 포함)
		assertThat(ids(ok(get("/api/listings").param("budgetMin", "1500").param("budgetMax", "1500.0000"))))
			.containsExactly(this.avante, this.nexo);
		// 소수 넷째 자리 = 1원: 1499.9999만 원 = 14,999,999원
		assertThat(ids(ok(get("/api/listings").param("budgetMax", "1499.9999")))).isEmpty();
		// 예산 조건이 있으면 가격 미확인(K5)은 제외
		assertThat(ids(ok(get("/api/listings").param("budgetMin", "0")))).containsExactly(this.avante, this.ev5,
				this.grandeur, this.nexo);
	}

	@Test
	void optionIdsRequireAllOptions() throws Exception {
		assertThat(ids(ok(get("/api/listings").param("optionIds", "smart_key")))).containsExactly(this.avante,
				this.ev5);
		assertThat(ids(ok(get("/api/listings").param("optionIds", "smart_key,seat_heat")))).containsExactly(this.ev5);
		assertThat(ids(ok(get("/api/listings").param("optionIds", "smart_key", "smart_key")))).containsExactly(
				this.avante, this.ev5);
	}

	@Test
	void searchesTextAcrossNameFields() throws Exception {
		assertThat(ids(ok(get("/api/listings").param("q", "아반")))).containsExactly(this.avante);
		assertThat(ids(ok(get("/api/listings").param("q", "기아 EV5 롱레인지")))).containsExactly(this.ev5);
		assertThat(ids(ok(get("/api/listings").param("q", "LPI")))).containsExactly(this.k5);
		// LIKE 특수문자는 글자 그대로
		assertThat(ids(ok(get("/api/listings").param("q", "%")))).isEmpty();
		assertThat(ids(ok(get("/api/listings").param("q", "_")))).isEmpty();
	}

	@ParameterizedTest(name = "{0}={1} → {2} {3}")
	@CsvSource(delimiter = '|', value = { "fuel|DIESELX|fuel|INVALID_VALUE", "mileageMin|-1|mileageMin|OUT_OF_RANGE",
			"mileageMax|1.5|mileageMax|INVALID_FORMAT", "budgetMin|1.12345|budgetMin|INVALID_FORMAT",
			"budgetMax|-100|budgetMax|INVALID_FORMAT", "budgetMax|1e3|budgetMax|INVALID_FORMAT",
			"optionIds|Smart-Key|optionIds|INVALID_FORMAT", "optionIds|not_in_catalog|optionIds|UNKNOWN_OPTION",
			"year|20240|year|OUT_OF_RANGE", "sort|PRICE_DESC|sort|INVALID_VALUE", "size|0|size|OUT_OF_RANGE",
			"size|101|size|OUT_OF_RANGE", "size|abc|size|INVALID_FORMAT", "cursor|not-a-cursor|cursor|INVALID_VALUE" })
	void rejectsInvalidParameters(String name, String value, String field, String code) throws Exception {
		JsonNode body = status(get("/api/listings").param(name, value), 400);
		assertThat(body.get("code").asString()).isEqualTo("INVALID_REQUEST");
		assertThat(body.get("errors").size()).isEqualTo(1);
		assertThat(body.get("errors").get(0).get("field").asString()).isEqualTo(field);
		assertThat(body.get("errors").get(0).get("code").asString()).isEqualTo(code);
	}

	@Test
	void reportsEveryInvalidFieldAndMinGreaterThanMax() throws Exception {
		JsonNode body = status(get("/api/listings").param("mileageMin", "100")
			.param("mileageMax", "10")
			.param("budgetMin", "3000")
			.param("budgetMax", "1000")
			.param("fuel", "WATER"), 400);
		List<String> errors = new ArrayList<>();
		body.get("errors").forEach((e) -> errors.add(e.get("field").asString() + ":" + e.get("code").asString()));
		assertThat(errors).containsExactlyInAnyOrder("fuel:INVALID_VALUE", "mileageMin:MIN_GREATER_THAN_MAX",
				"budgetMin:MIN_GREATER_THAN_MAX");
	}

	@Test
	void rejectsCursorFromAnotherSort() throws Exception {
		String cursor = ok(get("/api/listings").param("size", "1")).get("nextCursor").asString();
		JsonNode body = status(get("/api/listings").param("sort", "PRICE_ASC").param("cursor", cursor), 400);
		assertThat(body.get("errors").get(0).get("field").asString()).isEqualTo("cursor");
	}

	// ── 상세 ────────────────────────────────────────────────────

	@Test
	void detailShowsPriceChangeOptionsPhotosAndCondition() throws Exception {
		JsonNode body = ok(get("/api/listings/" + this.avante));

		assertThat(body.get("listingId").asLong()).isEqualTo(this.avante);
		assertThat(body.get("version").asInt()).isEqualTo(1);
		assertThat(body.get("source").get("name").asString()).isEqualTo("kbchachacha");
		assertThat(body.get("source").get("url").asString()).isEqualTo("https://kb.example/1001");
		assertThat(OffsetDateTime.parse(body.get("checkedAt").asString())).isAtSameInstantAs(T0.plusDays(3));
		assertThat(body.get("refreshFailed").asBoolean()).isFalse();
		assertThat(body.get("saleStatus").asString()).isEqualTo("ON_SALE");

		JsonNode price = body.get("price");
		assertThat(price.get("amountWon").asLong()).isEqualTo(15_000_000L);
		assertThat(price.get("status").asString()).isEqualTo("CONFIRMED");
		assertThat(price.get("previousAmountWon").asLong()).isEqualTo(16_000_000L);
		assertThat(OffsetDateTime.parse(price.get("changedAt").asString())).isAtSameInstantAs(T0.plusDays(2));

		JsonNode basic = body.get("basicInfo");
		assertThat(basic.get("modelYear").asInt()).isEqualTo(2021);
		assertThat(basic.get("mileageKm").asInt()).isEqualTo(30000);
		assertThat(basic.get("fuel").asString()).isEqualTo("GASOLINE");
		assertThat(basic.get("trim").asString()).isEqualTo("1.6 모던");
		assertThat(basic.get("transmission").isNull()).isTrue();
		assertThat(basic.get("color").isNull()).isTrue();

		assertThat(body.get("photos").size()).isEqualTo(2);
		assertThat(body.get("photos").get(0).get("url").asString()).isEqualTo("https://img.example/a1.jpg");
		assertThat(body.get("photos").get(0).get("order").asInt()).isEqualTo(1);
		assertThat(body.get("photos").get(0).get("kind").isNull()).isTrue();

		JsonNode options = body.get("options");
		assertThat(options.get("totalCount").asInt()).isEqualTo(3);
		List<String> categories = new ArrayList<>();
		options.get("categories")
			.forEach((c) -> c.get("items")
				.forEach((i) -> categories.add(c.get("categoryId").asString() + "/" + c.get("name").asString() + "/"
						+ i.get("optionId").asString() + "/" + i.get("name").asString())));
		assertThat(categories).containsExactly("convenience/편의·공조/smart_key/스마트키", "exterior/외관·조명/sunroof/선루프",
				"media/인포테인먼트/navigation/내비게이션");

		JsonNode condition = body.get("condition");
		assertThat(condition.get("frame").asString()).isEqualTo("NORMAL");
		assertThat(condition.get("accidentCount").isNull()).isTrue();
		assertThat(condition.get("insurance").get("myDamageCount").asInt()).isZero();
		assertThat(condition.get("insurance").get("otherDamageCount").asInt()).isZero();
		// 수리 부위가 수집되지 않았으면 0건이 아니라 미확인(null)
		assertThat(condition.get("inspection").get("status").isNull()).isTrue();
		assertThat(condition.get("inspection").get("exteriorRepairCount").isNull()).isTrue();
		assertThat(condition.get("inspection").get("panels").isNull()).isTrue();
	}

	@Test
	void detailWithRepairPanelsAndUnchangedPrice() throws Exception {
		JsonNode body = ok(get("/api/listings/" + this.ev5));

		assertThat(body.get("price").get("previousAmountWon").isNull()).isTrue();
		assertThat(body.get("price").get("changedAt").isNull()).isTrue();
		assertThat(body.get("photos").size()).isZero();

		JsonNode inspection = body.get("condition").get("inspection");
		assertThat(inspection.get("status").asString()).isEqualTo("AVAILABLE");
		assertThat(inspection.get("exteriorRepairCount").asInt()).isEqualTo(1);
		JsonNode panel = inspection.get("panels").get(0);
		assertThat(panel.get("partCode").asString()).isEqualTo("FRONT_FENDER_LEFT");
		assertThat(panel.get("partName").asString()).isEqualTo("앞 펜더(좌)");
		assertThat(panel.get("repairType").asString()).isEqualTo("EXCHANGE");
		assertThat(panel.get("description").isNull()).isTrue();

		// 성능점검 행이 없으면 골격·사고·보험 모두 미확인
		assertThat(body.get("condition").get("frame").isNull()).isTrue();
		assertThat(body.get("condition").get("insurance").get("myDamageCount").isNull()).isTrue();
	}

	@Test
	void detailOfListingWithoutDetailCrawlHasUnknownOptions() throws Exception {
		JsonNode body = ok(get("/api/listings/" + this.grandeur));
		assertThat(body.get("options").get("totalCount").isNull()).isTrue();
		assertThat(body.get("options").get("categories").size()).isZero();
		assertThat(body.get("basicInfo").get("fuel").isNull()).isTrue();
		assertThat(body.get("price").get("previousAmountWon").isNull()).isTrue();
	}

	@Test
	void detailWithoutOptionsHasZeroAndEmptyCategories() throws Exception {
		JsonNode body = ok(get("/api/listings/" + this.k5));
		assertThat(body.get("options").get("totalCount").asInt()).isZero();
		assertThat(body.get("options").get("categories").size()).isZero();
		assertThat(body.get("price").get("status").asString()).isEqualTo("UNKNOWN");
	}

	@Test
	void listAndDetailAgreeOnPriceAndStatus() throws Exception {
		for (JsonNode item : ok(get("/api/listings")).get("items")) {
			JsonNode detail = ok(get("/api/listings/" + item.get("listingId").asLong()));
			assertThat(detail.get("price").get("amountWon")).isEqualTo(item.get("price").get("amountWon"));
			assertThat(detail.get("price").get("status")).isEqualTo(item.get("price").get("status"));
			assertThat(detail.get("saleStatus")).isEqualTo(item.get("saleStatus"));
		}
	}

	@Test
	void soldMissingOrMalformedListingIsNotFound() throws Exception {
		for (String id : List.of(String.valueOf(this.sold), "999999999", "abc", "0", "-1")) {
			JsonNode body = status(get("/api/listings/" + id), 404);
			assertThat(body.get("code").asString()).as(id).isEqualTo("LISTING_NOT_FOUND");
		}
	}

	// ── 도우미 ──────────────────────────────────────────────────

	private long listing(String key, String maker, String model, String trim, Integer year, Integer mileage,
			String fuel, Long price, String status, boolean detailFetched) {
		return this.jdbc.queryForObject("""
				INSERT INTO market.listing (source, source_key, source_url, manufacturer, model_name, trim_name,
				  model_year, mileage_km, fuel, price_won, sale_status, thumbnail_url, source_checked_at, detail_fetched_at)
				VALUES ('kbchachacha', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				RETURNING id""", Long.class, key, "https://kb.example/" + key, maker, model, trim, year, mileage, fuel,
				price, status, "https://img.example/" + key + ".jpg", T0.plusDays(3),
				detailFetched ? T0.plusDays(1) : null);
	}

	private void price(long listingId, Long price, OffsetDateTime at) {
		this.jdbc.update("INSERT INTO market.listing_price_history (listing_id, price_won, checked_at) VALUES (?, ?, ?)",
				listingId, price, at);
	}

	private void options(long listingId, String... optionIds) {
		for (String optionId : optionIds) {
			this.jdbc.update("INSERT INTO market.listing_option (listing_id, option_id) VALUES (?, ?)", listingId,
					optionId);
		}
	}

	/** 커서를 따라 끝까지 읽고 id를 모은다. 페이지 수와 마지막 페이지 표시도 확인한다. */
	private List<Long> walk(Supplier<MockHttpServletRequestBuilder> request, int expectedPages) throws Exception {
		List<Long> ids = new ArrayList<>();
		JsonNode page = ok(request.get());
		int pages = 1;
		while (true) {
			ids.addAll(ids(page));
			if (!page.get("hasNext").asBoolean()) {
				assertThat(page.get("nextCursor").isNull()).isTrue();
				break;
			}
			page = ok(request.get().param("cursor", page.get("nextCursor").asString()));
			pages++;
			assertThat(pages).isLessThanOrEqualTo(expectedPages);
		}
		assertThat(pages).isEqualTo(expectedPages);
		return ids;
	}

	private JsonNode ok(MockHttpServletRequestBuilder request) throws Exception {
		return status(request, 200);
	}

	private JsonNode status(MockHttpServletRequestBuilder request, int expected) throws Exception {
		MockHttpServletResponse response = this.mvc.perform(request).andReturn().getResponse();
		String body = response.getContentAsString(StandardCharsets.UTF_8);
		assertThat(response.getStatus()).as(body).isEqualTo(expected);
		return JSON.readTree(body);
	}

	private static List<Long> ids(JsonNode body) {
		return map(body.get("items"), (n) -> n.get("listingId").asLong());
	}

	private static List<String> strings(JsonNode array) {
		return map(array, JsonNode::asString);
	}

	private static <T> List<T> map(JsonNode array, Function<JsonNode, T> f) {
		List<T> result = new ArrayList<>();
		array.forEach((n) -> result.add(f.apply(n)));
		return result;
	}

}
