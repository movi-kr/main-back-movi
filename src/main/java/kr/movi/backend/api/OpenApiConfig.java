package kr.movi.backend.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

/**
 * API 명세(OpenAPI) 기본 정보. Swagger UI: {@code /swagger-ui.html}, JSON: {@code /v3/api-docs}.
 */
// TODO(결정 필요): 운영 환경에서 Swagger UI·명세를 공개할지. 지금은 모든 프로필에서 켜져 있다
//  (개발 서버는 127.0.0.1:18080 루프백 바인딩이라 외부에 열려 있지 않다).
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

	@Bean
	OpenAPI moviOpenApi() {
		return new OpenAPI().info(new Info().title("MOVI API")
			.version("v1")
			.description("""
					중고차 매물 조회 API.

					- 미확인 값은 0이 아니라 null이다. 0은 없음이 확인된 경우만 쓴다.
					- 판매 종료(SOLD) 매물은 목록·건수·상세에 나오지 않는다.
					- 입력 오류는 400 `INVALID_REQUEST`와 필드별 오류 코드, 없는 매물은 404 `LISTING_NOT_FOUND`."""));
	}

}
