package kr.movi.backend;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 테스트용 PostgreSQL 컨테이너. 개발 DB와 같은 이미지(postgres:18.7-bookworm)를 사용하고,
 * {@link ServiceConnection}으로 DataSource 접속 정보를 자동 주입한다. (개발 DB·비밀값 미사용)
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18.7-bookworm"));
	}

}
