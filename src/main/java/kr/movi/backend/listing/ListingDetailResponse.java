package kr.movi.backend.listing;

import java.time.OffsetDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * GET /api/listings/{listingId} 응답. 미확인 값은 0이 아니라 null.
 */
@Schema(name = "ListingDetail", description = "매물 상세. 미확인 값은 null")
public record ListingDetailResponse(long listingId,
		@Schema(description = "매물 정보 버전 (가격이 바뀌면 1 증가)") int version, Source source,
		@Schema(description = "출처에서 마지막으로 확인한 시각", nullable = true) OffsetDateTime checkedAt,
		@Schema(description = "마지막 상세 재수집 실패 여부") boolean refreshFailed, String manufacturer,
		String modelName, @Schema(nullable = true) String trimName, Price price,
		@Schema(allowableValues = { "ON_SALE" }) String saleStatus, BasicInfo basicInfo,
		@Schema(description = "사진. 없으면 []") List<Photo> photos, Options options, Condition condition) {

	@Schema(name = "ListingSource")
	public record Source(@Schema(description = "출처 사이트", example = "kbchachacha") String name,
			@Schema(nullable = true) String url) {
	}

	/**
	 * @param previousAmountWon 직전 가격. 가격이 바뀐 적 있을 때만 (없으면 null)
	 * @param changedAt 마지막으로 가격이 바뀐 시각. 바뀐 적 없으면 null
	 */
	@Schema(name = "ListingDetailPrice", description = "현금 매매가 (원 단위 정수)")
	public record Price(@Schema(description = "가격(원). 미확인이면 null", nullable = true) Long amountWon,
			@Schema(allowableValues = { "CONFIRMED", "UNKNOWN" }) String status,
			@Schema(description = "직전 가격. 가격이 바뀐 적 있을 때만", nullable = true) Long previousAmountWon,
			@Schema(description = "마지막으로 가격이 바뀐 시각. 바뀐 적 없으면 null", nullable = true) OffsetDateTime changedAt) {
	}

	@Schema(name = "ListingBasicInfo", description = "제원. 일부 미확인이면 해당 필드만 null")
	public record BasicInfo(@Schema(nullable = true) Integer modelYear, @Schema(nullable = true) Integer mileageKm,
			@Schema(nullable = true,
					allowableValues = { "GASOLINE", "DIESEL", "HYBRID", "EV", "LPG", "HYDROGEN" }) String fuel,
			@Schema(nullable = true) String trim,
			@Schema(description = "수집기가 아직 채우지 않아 지금은 null", nullable = true,
					allowableValues = { "AUTO", "MANUAL" }) String transmission,
			@Schema(description = "수집기가 아직 채우지 않아 지금은 null", nullable = true) String color) {
	}

	/**
	 * @param kind EXTERIOR / INTERIOR. 수집기가 아직 구분하지 않아 지금은 null
	 */
	@Schema(name = "ListingPhoto")
	public record Photo(String url,
			@Schema(description = "수집기가 아직 구분하지 않아 지금은 null", nullable = true,
					allowableValues = { "EXTERIOR", "INTERIOR" }) String kind,
			@Schema(description = "보여줄 순서 (1부터)") int order) {
	}

	/**
	 * @param totalCount 옵션 수. 상세 미수집이면 null (옵션 없음이 확인된 경우만 0)
	 */
	@Schema(name = "ListingOptions", description = "옵션 8개 분류별 공통 옵션. 옵션 없음은 totalCount 0, categories []")
	public record Options(@Schema(description = "옵션 수. 상세 미수집이면 null", nullable = true) Integer totalCount,
			List<Category> categories) {
	}

	@Schema(name = "ListingOptionCategory")
	public record Category(@Schema(example = "convenience") String categoryId,
			@Schema(example = "편의·공조") String name, List<Item> items) {
	}

	@Schema(name = "ListingOptionItem")
	public record Item(@Schema(example = "smart_key") String optionId, @Schema(example = "스마트키") String name) {
	}

	@Schema(name = "ListingCondition", description = "차량 상태")
	public record Condition(Inspection inspection,
			@Schema(description = "골격 상태. 미확인이면 null", nullable = true,
					allowableValues = { "NORMAL", "ABNORMAL" }) String frame,
			@Schema(description = "사고 횟수. 수집기가 아직 채우지 않아 지금은 null", nullable = true) Integer accidentCount,
			Insurance insurance) {
	}

	/**
	 * @param status AVAILABLE / NONE. 판단 근거가 없으면 null
	 * @param exteriorRepairCount 외판 수리 부위 수. 점검 부위가 수집되지 않았으면 null
	 * @param panels 부위별 수리 내역. 수집되지 않았으면 null
	 */
	@Schema(name = "ListingInspection", description = "성능점검. 수리 부위가 수집되지 않았으면 세 값 모두 null (0건이 아님)")
	public record Inspection(
			@Schema(nullable = true, allowableValues = { "AVAILABLE", "NONE" }) String status,
			@Schema(nullable = true) Integer exteriorRepairCount, @Schema(nullable = true) List<Panel> panels) {
	}

	@Schema(name = "ListingInspectionPanel")
	public record Panel(@Schema(example = "FRONT_FENDER_LEFT") String partCode, String partName,
			@Schema(allowableValues = { "EXCHANGE", "SHEET_METAL" }) String repairType,
			@Schema(nullable = true) String description) {
	}

	@Schema(name = "ListingInsurance", description = "보험 이력. 미확인이면 null, 0은 없음이 확인된 경우")
	public record Insurance(@Schema(nullable = true) Integer myDamageCount,
			@Schema(nullable = true) Integer otherDamageCount) {
	}

}
