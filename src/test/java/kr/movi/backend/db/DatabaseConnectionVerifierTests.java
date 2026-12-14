package kr.movi.backend.db;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.zaxxer.hikari.HikariDataSource;

import kr.movi.backend.TestcontainersConfiguration;

/**
 * 실제 PostgreSQL(Testcontainers)에 애플리케이션 DataSource로 SELECT 1을 실행해 검증한다.
 */
@SpringBootTest(properties = "movi.db.startup-check=true")
@Import(TestcontainersConfiguration.class)
class DatabaseConnectionVerifierTests {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private DatabaseConnectionVerifier verifier;

	@Test
	void dataSourceIsHikariWithConfiguredPool() {
		assertThat(this.dataSource).isInstanceOf(HikariDataSource.class);
		HikariDataSource hikari = (HikariDataSource) this.dataSource;
		assertThat(hikari.getPoolName()).isEqualTo("movi-hikari");
		assertThat(hikari.getMaximumPoolSize()).isEqualTo(5);
	}

	@Test
	void selectOneSucceedsThroughApplicationDataSource() {
		DatabaseConnectionVerifier.Result result = this.verifier.verify();

		assertThat(result.selectOne()).isEqualTo(1);
		assertThat(result.productName()).isEqualTo("PostgreSQL");
		assertThat(result.productVersion()).startsWith("18.7");
		assertThat(result.database()).isNotBlank();
		assertThat(result.user()).isNotBlank();
	}

}
