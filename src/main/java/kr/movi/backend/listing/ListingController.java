package kr.movi.backend.listing;

import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.Explode;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import kr.movi.backend.api.ApiExceptionHandler.ErrorResponse;
import kr.movi.backend.api.NotFoundException;

/**
 * 차량 목록·상세 API.
 */
@RestController
@RequestMapping("/api/listings")
@Tag(name = "Listings", description = "차량 목록·상세")
public class ListingController {

	private static final String INVALID_REQUEST_EXAMPLE = """
			{"code": "INVALID_REQUEST", "errors": [
			  {"field": "mileageMin", "code": "MIN_GREATER_THAN_MAX"},
			  {"field": "fuel", "code": "INVALID_VALUE"}]}""";

	private static final String NOT_FOUND_EXAMPLE = """
			{"code": "LISTING_NOT_FOUND", "errors": []}""";

	private final ListingService service;

	ListingController(ListingService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "판매 중 매물 목록", description = """
			판매 중(ON_SALE) 매물을 커서 방식으로 돌려준다. SOLD는 items와 totalCount에서 제외한다.

			- 정렬값이 같으면 listingId 오름차순.
			- 다음 페이지는 응답의 `nextCursor`를 `cursor`로 넘긴다. 마지막 페이지는 `hasNext=false`, `nextCursor=null`.
			- 입력 오류는 잘못된 필드를 모두 모아 400으로 돌려준다.""")
	@Parameter(name = "fuel", in = ParameterIn.QUERY, explode = Explode.TRUE,
			description = "연료. 여러 번 주거나 쉼표로 이어 준다 (하나라도 맞으면 포함)",
			array = @ArraySchema(schema = @Schema(type = "string",
					allowableValues = { "GASOLINE", "DIESEL", "HYBRID", "EV", "LPG", "HYDROGEN" })))
	@Parameter(name = "mileageMin", in = ParameterIn.QUERY, description = "최소 주행거리 (km, 0 이상, mileageMax 이하)",
			schema = @Schema(type = "integer", format = "int32", minimum = "0"))
	@Parameter(name = "mileageMax", in = ParameterIn.QUERY, description = "최대 주행거리 (km, 0 이상)",
			schema = @Schema(type = "integer", format = "int32", minimum = "0"))
	@Parameter(name = "budgetMin", in = ParameterIn.QUERY,
			description = "최소 예산 (만 원, 소수 넷째 자리까지). 서버에서 원으로 바꿔 비교하며, 예산 조건이 있으면 가격 미확인 매물은 제외",
			schema = @Schema(type = "string", pattern = "^\\d{1,12}(\\.\\d{1,4})?$", example = "1500"))
	@Parameter(name = "budgetMax", in = ParameterIn.QUERY, description = "최대 예산 (만 원, 소수 넷째 자리까지)",
			schema = @Schema(type = "string", pattern = "^\\d{1,12}(\\.\\d{1,4})?$", example = "2500.5"))
	@Parameter(name = "optionIds", in = ParameterIn.QUERY, explode = Explode.TRUE,
			description = "공통 옵션 ID. 쉼표로 이어 준다 (모두 가진 매물만, 최대 30개)",
			array = @ArraySchema(schema = @Schema(type = "string", example = "smart_key")))
	@Parameter(name = "manufacturer", in = ParameterIn.QUERY, description = "제조사 (일치)",
			schema = @Schema(type = "string", maxLength = 50, example = "기아"))
	@Parameter(name = "model", in = ParameterIn.QUERY, description = "모델명 (일치, 공통 모델 ID 매핑 전까지 문자열)",
			schema = @Schema(type = "string", maxLength = 100, example = "EV5"))
	@Parameter(name = "year", in = ParameterIn.QUERY, description = "연식",
			schema = @Schema(type = "integer", format = "int32", minimum = "1900", maximum = "2100"))
	@Parameter(name = "q", in = ParameterIn.QUERY, description = "검색어 (제조사·모델·트림 부분 일치, 대소문자 무시)",
			schema = @Schema(type = "string", maxLength = 50))
	@Parameter(name = "sort", in = ParameterIn.QUERY,
			description = "정렬. 생략하면 기본(등록순, 지금은 listingId 오름차순). PRICE_ASC는 가격 미확인 매물이 맨 뒤",
			schema = @Schema(type = "string", allowableValues = { "PRICE_ASC" }))
	@Parameter(name = "size", in = ParameterIn.QUERY, description = "페이지 크기",
			schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100", defaultValue = "20"))
	@Parameter(name = "cursor", in = ParameterIn.QUERY, description = "이전 응답의 nextCursor (같은 sort로만)",
			schema = @Schema(type = "string"))
	@ApiResponse(responseCode = "200", description = "목록")
	@ApiResponse(responseCode = "400", description = "입력 오류",
			content = @Content(schema = @Schema(implementation = ErrorResponse.class),
					examples = @ExampleObject(value = INVALID_REQUEST_EXAMPLE)))
	public ListingPageResponse list(@Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
		return this.service.search(ListingSearchCriteria.from(params));
	}

	@GetMapping("/{listingId}")
	@Operation(summary = "매물 상세", description = "판매 중 매물 한 건. 없거나 판매 종료면 404 LISTING_NOT_FOUND.")
	@Parameter(name = "listingId", in = ParameterIn.PATH, required = true, description = "매물 ID",
			schema = @Schema(type = "integer", format = "int64", minimum = "1"))
	@ApiResponse(responseCode = "200", description = "상세")
	@ApiResponse(responseCode = "404", description = "없는 매물 또는 판매 종료",
			content = @Content(schema = @Schema(implementation = ErrorResponse.class),
					examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
	public ListingDetailResponse detail(@PathVariable String listingId) {
		return this.service.detail(parseId(listingId));
	}

	private static long parseId(String value) {
		try {
			long id = Long.parseLong(value);
			if (id > 0) {
				return id;
			}
		}
		catch (NumberFormatException ex) {
			// 숫자가 아닌 ID는 없는 매물로 본다
		}
		throw new NotFoundException(ListingService.LISTING_NOT_FOUND);
	}

}
