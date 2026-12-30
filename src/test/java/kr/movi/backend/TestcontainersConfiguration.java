package kr.movi.backend;

import org.springframework.boot.flyway.autoconfigure.FlywayConnectionDetails;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트용 PostgreSQL 컨테이너. 개발 DB와 같은 이미지(postgres:18.7-bookworm)를 사용하고,
 * {@link ServiceConnection}으로 DataSource 접속 정보를 자동 주입한다. (개발 DB·비밀값 미사용)
 * <p>
 * 운영과 같은 역할·스키마(movi_owner 소유의 market, ingestion)를 init 스크립트로 만들고,
 * Flyway는 운영처럼 movi_owner로 마이그레이션한다. (ServiceConnection은 DataSource에만 적용)
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	public static final String OWNER_USER = "movi_owner";

	public static final String OWNER_PASSWORD = "test-owner";

	@Bean
	@ServiceConnection(type = JdbcConnectionDetails.class)
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18.7-bookworm"))
			.withInitScript("db/test-roles.sql");
	}

	@Bean
	FlywayConnectionDetails flywayConnectionDetails(PostgreSQLContainer postgres) {
		return new FlywayConnectionDetails() {

			@Override
			public String getJdbcUrl() {
				return postgres.getJdbcUrl();
			}

			@Override
			public String getUsername() {
				return OWNER_USER;
			}

			@Override
			public String getPassword() {
				return OWNER_PASSWORD;
			}

		};
	}

}
