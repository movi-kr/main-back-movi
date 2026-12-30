package kr.movi.backend.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import kr.movi.backend.TestcontainersConfiguration;

/**
 * Flyway V1~V5가 market·ingestion 스키마에 테이블 15개, 옵션 카탈로그·매핑, 역할별 권한, 연료 값 주석을 만드는지 검증한다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FlywayMigrationTests {

	private static final List<String> MARKET_TABLES = List.of("car_model", "inspection_panel", "listing",
			"listing_inspection", "listing_option", "listing_photo", "listing_price_history", "model_alias",
			"option_alias", "option_category", "option_item");

	private static final List<String> INGESTION_TABLES = List.of("crawl_recheck", "crawl_run", "listing_raw",
			"unmapped_option");

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void appliesAllMigrationsAsOwner() {
		List<String> versions = this.jdbc.queryForList(
				"SELECT version FROM market.flyway_schema_history WHERE success ORDER BY installed_rank", String.class);
		assertThat(versions).containsExactly("1", "2", "3", "4", "5");
		assertThat(this.jdbc.queryForList("SELECT DISTINCT installed_by FROM market.flyway_schema_history",
				String.class))
			.containsExactly(TestcontainersConfiguration.OWNER_USER);
	}

	@Test
	void createsFifteenTablesOwnedByMoviOwner() {
		assertThat(tables("market")).containsExactlyElementsOf(MARKET_TABLES);
		assertThat(tables("ingestion")).containsExactlyElementsOf(INGESTION_TABLES);
		assertThat(this.jdbc.queryForList(
				"SELECT DISTINCT tableowner FROM pg_tables WHERE schemaname IN ('market','ingestion')", String.class))
			.containsExactly("movi_owner");
		assertThat(tables("public")).isEmpty();
	}

	@Test
	void seedsOptionCatalog() {
		assertThat(count("market.option_category")).isEqualTo(8);
		assertThat(count("market.option_item")).isEqualTo(64);
		assertThat(this.jdbc.queryForList(
				"SELECT count(*) FROM market.option_item GROUP BY category_id", Integer.class))
			.containsOnly(8);
	}

	@Test
	void kbchachachaOptionAliasesPointToCatalog() {
		assertThat(count("market.option_alias")).isEqualTo(6);
		assertThat(this.jdbc.queryForObject("""
				SELECT count(*) FROM market.option_alias a
				LEFT JOIN market.option_item i ON i.id = a.option_id
				WHERE a.source = 'kbchachacha' AND i.id IS NULL""", Integer.class)).isZero();
	}

	@Test
	void fuelColumnCommentListsHydrogen() {
		assertThat(this.jdbc.queryForObject("SELECT col_description('market.listing'::regclass, a.attnum)"
				+ " FROM pg_attribute a WHERE a.attrelid = 'market.listing'::regclass AND a.attname = 'fuel'",
				String.class))
			.contains("HYDROGEN");
	}

	@ParameterizedTest(name = "{0} {2} {1} = {3}")
	@CsvSource({
			// movi_app: market SELECT만, ingestion은 crawl_recheck INSERT만
			"movi_app, market.listing, SELECT, true",
			"movi_app, market.listing, INSERT, false",
			"movi_app, market.listing, UPDATE, false",
			"movi_app, ingestion.crawl_recheck, INSERT, true",
			"movi_app, ingestion.crawl_recheck, SELECT, false",
			"movi_app, ingestion.listing_raw, SELECT, false",
			"movi_app, market.flyway_schema_history, SELECT, false",
			// movi_ingestion: 두 스키마 SELECT·INSERT·UPDATE, DELETE는 지정 테이블만
			"movi_ingestion, ingestion.listing_raw, DELETE, true",
			"movi_ingestion, ingestion.crawl_run, DELETE, false",
			"movi_ingestion, ingestion.crawl_run, UPDATE, true",
			"movi_ingestion, market.listing, INSERT, true",
			"movi_ingestion, market.listing, DELETE, false",
			"movi_ingestion, market.listing_option, DELETE, true",
			"movi_ingestion, market.listing_photo, DELETE, true",
			"movi_ingestion, market.inspection_panel, DELETE, true",
			"movi_ingestion, market.option_item, DELETE, false" })
	void grantsTablePrivilegesPerRole(String role, String table, String privilege, boolean expected) {
		assertThat(this.jdbc.queryForObject("SELECT has_table_privilege(?, ?, ?)", Boolean.class, role, table,
				privilege))
			.isEqualTo(expected);
	}

	@ParameterizedTest(name = "{0} CREATE ON SCHEMA {1} = false")
	@CsvSource({ "movi_app, market", "movi_app, ingestion", "movi_ingestion, market", "movi_ingestion, ingestion" })
	void appRolesCannotCreateTables(String role, String schema) {
		assertThat(this.jdbc.queryForObject("SELECT has_schema_privilege(?, ?, 'CREATE')", Boolean.class, role,
				schema))
			.isFalse();
	}

	@Test
	void sequencesUsableForInserts() {
		assertThat(this.jdbc.queryForObject(
				"SELECT has_sequence_privilege('movi_ingestion', 'market.listing_id_seq', 'USAGE')", Boolean.class))
			.isTrue();
		assertThat(this.jdbc.queryForObject(
				"SELECT has_sequence_privilege('movi_app', 'ingestion.crawl_recheck_id_seq', 'USAGE')",
				Boolean.class))
			.isTrue();
	}

	private List<String> tables(String schema) {
		return this.jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname = ? AND tablename <> 'flyway_schema_history' ORDER BY tablename",
				String.class, schema);
	}

	private int count(String table) {
		return this.jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

}
