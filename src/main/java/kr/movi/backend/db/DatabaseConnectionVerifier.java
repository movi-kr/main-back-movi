package kr.movi.backend.db;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 기동 시 애플리케이션의 실제 DataSource(HikariCP)로 {@code SELECT 1}을 실행해 DB 연결을 검증한다.
 * <p>
 * 비밀값(비밀번호, 전체 JDBC URL)은 로그에 남기지 않고, 접속한 DB·계정·서버 버전만 기록한다.
 * 검증에 실패하면 예외를 던져 기동을 중단한다.
 */
@Component
@ConditionalOnProperty(name = "movi.db.startup-check", havingValue = "true")
public class DatabaseConnectionVerifier implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DatabaseConnectionVerifier.class);

	private final DataSource dataSource;

	private final JdbcTemplate jdbcTemplate;

	public DatabaseConnectionVerifier(DataSource dataSource, JdbcTemplate jdbcTemplate) {
		this.dataSource = dataSource;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public void run(ApplicationArguments args) {
		Result result = verify();
		log.info("DB connection check OK: SELECT 1 => {} (database={}, user={}, server={} {})", result.selectOne(),
				result.database(), result.user(), result.productName(), result.productVersion());
	}

	public Result verify() {
		Integer selectOne = this.jdbcTemplate.queryForObject("SELECT 1", Integer.class);
		if (selectOne == null || selectOne != 1) {
			throw new IllegalStateException("DB connection check failed: SELECT 1 returned " + selectOne);
		}
		String database = this.jdbcTemplate.queryForObject("SELECT current_database()", String.class);
		String user = this.jdbcTemplate.queryForObject("SELECT current_user", String.class);
		try (Connection connection = this.dataSource.getConnection()) {
			DatabaseMetaData metaData = connection.getMetaData();
			return new Result(selectOne, database, user, metaData.getDatabaseProductName(),
					metaData.getDatabaseProductVersion());
		}
		catch (SQLException ex) {
			throw new IllegalStateException("DB connection check failed: cannot read database metadata", ex);
		}
	}

	public record Result(int selectOne, String database, String user, String productName, String productVersion) {
	}

}
