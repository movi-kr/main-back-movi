package kr.movi.backend.listing;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * GET /api/listings 응답. 마지막 페이지는 {@code hasNext=false}, {@code nextCursor=null}.
 */
@Schema(name = "ListingPage", description = "매물 목록 한 페이지")
public record ListingPageResponse(List<Item> items,
		@Schema(description = "조건에 맞는 판매 중 매물 수 (SOLD 제외, 커서와 무관)") long totalCount,
		@Schema(description = "다음 페이지 커서. 마지막 페이지면 null", nullable = true) String nextCursor,
		boolean hasNext) {

	/**
	 * 목록 카드 한 건. 미확인 값은 0이 아니라 null.
	 *
	 * @param mainOptions 주요 옵션 이름. 상세를 아직 받지 않은 매물은 옵션이 미확인이라 null
	 * @param optionCount 옵션 수. 상세 미수집이면 null, 상세를 받았는데 옵션이 없으면 0
	 */
	@Schema(name = "ListingSummary", description = "목록 카드 한 건. 미확인 값은 null")
	public record Item(long listingId,
			@Schema(description = "매물 정보 버전 (가격이 바뀌면 1 증가)") int version,
			String manufacturer, String modelName, @Schema(nullable = true) String trimName,
			@Schema(nullable = true) Integer modelYear, @Schema(nullable = true) Integer mileageKm,
			@Schema(description = "연료. 상세 미수집이면 null", nullable = true,
					allowableValues = { "GASOLINE", "DIESEL", "HYBRID", "EV", "LPG", "HYDROGEN" }) String fuel,
			Price price, @Schema(allowableValues = { "ON_SALE" }) String saleStatus,
			@Schema(nullable = true) String thumbnailUrl,
			@Schema(description = "주요 옵션 이름 (정해 둔 옵션 중 가진 것만). 상세 미수집이면 null",
					nullable = true, example = "[\"내비게이션\", \"선루프\"]") List<String> mainOptions,
			@Schema(description = "옵션 수. 상세 미수집이면 null, 옵션이 없음이 확인되면 0",
					nullable = true) Integer optionCount) {
	}

	/**
	 * @param status 가격이 있으면 CONFIRMED, 없으면 UNKNOWN
	 */
	@Schema(name = "ListingPrice", description = "현금 매매가 (원 단위 정수)")
	public record Price(@Schema(description = "가격(원). 미확인이면 null", nullable = true) Long amountWon,
			@Schema(allowableValues = { "CONFIRMED", "UNKNOWN" }) String status) {
	}

}
