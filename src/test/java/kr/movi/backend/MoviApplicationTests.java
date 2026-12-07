package kr.movi.backend;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

/**
 * 실제 내장 Tomcat을 임의 포트로 띄우고 HTTP로 Actuator Health Endpoint를 검증한다.
 * DataSource는 Testcontainers PostgreSQL을 사용한다.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class MoviApplicationTests {

	private static final HttpClient HTTP = HttpClient.newHttpClient();

	@Value("${local.server.port}")
	private int port;

	@Test
	void contextLoads() {
		assertThat(port).isPositive();
	}

	@ParameterizedTest
	@ValueSource(strings = { "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness" })
	void healthEndpointsReturnUp(String path) throws Exception {
		HttpResponse<String> response = get(path);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).containsPattern("\"status\"\\s*:\\s*\"UP\"");
		// show-details / show-components: never → 상세 정보 비노출
		assertThat(response.body()).doesNotContain("components", "details");
	}

	@ParameterizedTest
	@ValueSource(strings = { "/actuator", "/actuator/env", "/actuator/info", "/actuator/beans",
			"/actuator/configprops", "/actuator/metrics", "/actuator/heapdump" })
	void nonHealthActuatorEndpointsAreNotExposed(String path) throws Exception {
		assertThat(get(path).statusCode()).isEqualTo(404);
	}

	private HttpResponse<String> get(String path) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build();
		return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
	}

}
