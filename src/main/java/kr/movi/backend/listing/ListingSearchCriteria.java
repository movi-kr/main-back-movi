package kr.movi.backend.listing;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.util.MultiValueMap;

import kr.movi.backend.api.FieldError;
import kr.movi.backend.api.InvalidRequestException;

/**
 * GET /api/listings 검색 조건 (검증·변환을 마친 값).
 *
 * @param fuels 연료 (하나라도 맞으면 포함), 비어 있으면 조건 없음
 * @param budgetMinWon 예산 하한 (원). 예산 조건이 있으면 가격 미확인 매물은 제외
 * @param optionIds 공통 옵션 ID (모두 가진 매물만)
 * @param model 모델명 문자열 (공통 모델 ID 매핑 전까지 임시)
 */
public record ListingSearchCriteria(List<String> fuels, Integer mileageMin, Integer mileageMax, Long budgetMinWon,
		Long budgetMaxWon, List<String> optionIds, String manufacturer, String model, Integer year, String q,
		ListingSort sort, int size, ListingCursor cursor) {

	static final Set<String> FUELS = Set.of("GASOLINE", "DIESEL", "HYBRID", "EV", "LPG", "HYDROGEN");

	static final int DEFAULT_SIZE = 20;

	// TODO(결정 필요): size 상한. 스펙에는 기본값(20)만 있어 임시로 100까지 받는다.
	static final int MAX_SIZE = 100;

	static final int MAX_OPTION_IDS = 30;

	/** 만 원 단위, 소수 넷째 자리까지 (넷째 자리 = 1원). 정수부는 12자리까지. */
	private static final Pattern BUDGET = Pattern.compile("\\d{1,12}(\\.\\d{1,4})?");

	private static final Pattern OPTION_ID = Pattern.compile("[a-z0-9_]{1,40}");

	private static final Pattern INTEGER = Pattern.compile("-?\\d{1,10}");

	public boolean hasBudget() {
		return this.budgetMinWon != null || this.budgetMaxWon != null;
	}

	/**
	 * 쿼리 파라미터를 검증해 검색 조건으로 바꾼다. 잘못된 값이 있으면 필드별 오류를 모두 모아 400으로 던진다.
	 * 반복 지정할 수 있는 값(fuel, optionIds)은 여러 번 주거나 쉼표로 이어 줄 수 있다.
	 */
	public static ListingSearchCriteria from(MultiValueMap<String, String> params) {
		Parser p = new Parser(params);

		List<String> fuels = p.list("fuel");
		if (!fuels.stream().allMatch(FUELS::contains)) {
			p.error("fuel", FieldError.INVALID_VALUE);
		}

		Integer mileageMin = p.integer("mileageMin", 0, Integer.MAX_VALUE);
		Integer mileageMax = p.integer("mileageMax", 0, Integer.MAX_VALUE);
		if (mileageMin != null && mileageMax != null && mileageMin > mileageMax) {
			p.error("mileageMin", FieldError.MIN_GREATER_THAN_MAX);
		}

		Long budgetMin = p.budgetWon("budgetMin");
		Long budgetMax = p.budgetWon("budgetMax");
		if (budgetMin != null && budgetMax != null && budgetMin > budgetMax) {
			p.error("budgetMin", FieldError.MIN_GREATER_THAN_MAX);
		}

		List<String> optionIds = p.list("optionIds");
		if (optionIds.size() > MAX_OPTION_IDS) {
			p.error("optionIds", FieldError.OUT_OF_RANGE);
		}
		else if (!optionIds.stream().allMatch((id) -> OPTION_ID.matcher(id).matches())) {
			p.error("optionIds", FieldError.INVALID_FORMAT);
		}

		String manufacturer = p.text("manufacturer", 50);
		String model = p.text("model", 100);
		Integer year = p.integer("year", 1900, 2100);
		String q = p.text("q", 50);

		ListingSort sort = ListingSort.DEFAULT;
		String sortValue = p.text("sort", 20);
		if (sortValue != null) {
			if ("PRICE_ASC".equals(sortValue)) {
				sort = ListingSort.PRICE_ASC;
			}
			else {
				p.error("sort", FieldError.INVALID_VALUE);
			}
		}

		Integer size = p.integer("size", 1, MAX_SIZE);

		ListingCursor cursor = null;
		String cursorValue = p.text("cursor", 200);
		if (cursorValue != null) {
			cursor = ListingCursor.decode(cursorValue);
			if (cursor == null || cursor.sort() != sort) {
				p.error("cursor", FieldError.INVALID_VALUE);
			}
		}

		p.throwIfErrors();
		return new ListingSearchCriteria(fuels, mileageMin, mileageMax, budgetMin, budgetMax, optionIds, manufacturer,
				model, year, q, sort, (size != null) ? size : DEFAULT_SIZE, cursor);
	}

	private static final class Parser {

		private final MultiValueMap<String, String> params;

		private final List<FieldError> errors = new ArrayList<>();

		Parser(MultiValueMap<String, String> params) {
			this.params = params;
		}

		void error(String field, String code) {
			if (this.errors.stream().noneMatch((e) -> e.field().equals(field))) {
				this.errors.add(new FieldError(field, code));
			}
		}

		void throwIfErrors() {
			if (!this.errors.isEmpty()) {
				throw new InvalidRequestException(this.errors);
			}
		}

		/** 앞뒤 공백을 뺀 값, 없거나 비어 있으면 null. */
		String text(String name, int maxLength) {
			String value = this.params.getFirst(name);
			if (value == null || value.isBlank()) {
				return null;
			}
			value = value.strip();
			if (value.length() > maxLength) {
				error(name, FieldError.OUT_OF_RANGE);
				return null;
			}
			return value;
		}

		/** 여러 번 주거나 쉼표로 이은 값. 중복은 한 번만, 순서 유지. */
		List<String> list(String name) {
			List<String> raw = this.params.get(name);
			if (raw == null) {
				return List.of();
			}
			Set<String> values = new LinkedHashSet<>();
			for (String item : raw) {
				for (String part : item.split(",")) {
					if (!part.isBlank()) {
						values.add(part.strip());
					}
				}
			}
			return List.copyOf(values);
		}

		Integer integer(String name, int min, int max) {
			String value = text(name, 11);
			if (value == null) {
				return null;
			}
			if (!INTEGER.matcher(value).matches()) {
				error(name, FieldError.INVALID_FORMAT);
				return null;
			}
			long number = Long.parseLong(value);
			if (number < min || number > max) {
				error(name, FieldError.OUT_OF_RANGE);
				return null;
			}
			return (int) number;
		}

		/** 만 원 단위 값(소수 넷째 자리까지)을 원으로 바꾼다. */
		Long budgetWon(String name) {
			String value = text(name, 17);
			if (value == null) {
				return null;
			}
			if (!BUDGET.matcher(value).matches()) {
				error(name, FieldError.INVALID_FORMAT);
				return null;
			}
			return new BigDecimal(value).movePointRight(4).longValueExact();
		}

	}

}
