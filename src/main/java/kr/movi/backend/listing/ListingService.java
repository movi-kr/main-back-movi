package kr.movi.backend.listing;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import kr.movi.backend.api.FieldError;
import kr.movi.backend.api.InvalidRequestException;
import kr.movi.backend.api.NotFoundException;

/**
 * 매물 목록·상세 조회.
 * <p>
 * 한 요청 안의 여러 쿼리(목록과 건수, 상세와 하위 항목)는 같은 시점의 데이터를 보도록 REPEATABLE READ로 읽는다.
 * <p>
 * TODO(결정 필요): 상세를 아직 받지 않은 매물(수집기 상세 미수집) 처리. 수집기에 상세만 따로 도는 수집을 추가해
 * 채울 예정이며, 그 전까지 API는 미확인 값(연료, 옵션 수, 주요 옵션 등)을 null로 내리고 목록에서 빼지 않는다.
 */
@Service
public class ListingService {

	static final String LISTING_NOT_FOUND = "LISTING_NOT_FOUND";

	private final ListingRepository repository;

	ListingService(ListingRepository repository) {
		this.repository = repository;
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public ListingPageResponse search(ListingSearchCriteria criteria) {
		Set<String> known = this.repository.existingOptionIds(criteria.optionIds());
		if (known.size() != criteria.optionIds().size()) {
			throw new InvalidRequestException(List.of(new FieldError("optionIds", FieldError.UNKNOWN_OPTION)));
		}

		List<ListingRepository.SummaryRow> rows = this.repository.search(criteria, criteria.size() + 1);
		boolean hasNext = rows.size() > criteria.size();
		List<ListingRepository.SummaryRow> page = hasNext ? rows.subList(0, criteria.size()) : rows;

		Map<Long, Map<String, String>> mainOptionNames = this.repository
			.optionNames(page.stream().map(ListingRepository.SummaryRow::id).toList(), MainOptions.OPTION_IDS);
		List<ListingPageResponse.Item> items = page.stream()
			.map((row) -> toItem(row, mainOptionNames.getOrDefault(row.id(), Map.of())))
			.toList();

		String nextCursor = null;
		if (hasNext) {
			ListingRepository.SummaryRow last = page.get(page.size() - 1);
			nextCursor = ListingCursor.after(criteria.sort(), last.priceWon(), last.id()).encode();
		}
		return new ListingPageResponse(items, this.repository.count(criteria), nextCursor, hasNext);
	}

	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public ListingDetailResponse detail(long listingId) {
		ListingRepository.DetailRow row = this.repository.findOnSale(listingId);
		if (row == null) {
			throw new NotFoundException(LISTING_NOT_FOUND);
		}

		List<ListingRepository.PricePoint> prices = this.repository.latestPrices(listingId);
		// 이력은 첫 수집 1건 + 가격이 바뀔 때마다 1건. 2건 이상이면 바뀐 적이 있다.
		boolean changed = prices.size() > 1;
		ListingDetailResponse.Price price = new ListingDetailResponse.Price(row.priceWon(), priceStatus(row.priceWon()),
				changed ? prices.get(1).priceWon() : null, changed ? prices.get(0).checkedAt() : null);

		ListingDetailResponse.Options options;
		if (row.detailFetched()) {
			List<ListingDetailResponse.Category> categories = this.repository.optionCategories(listingId);
			int total = categories.stream().mapToInt((c) -> c.items().size()).sum();
			options = new ListingDetailResponse.Options(total, categories);
		}
		else {
			options = new ListingDetailResponse.Options(null, List.of());
		}

		return new ListingDetailResponse(row.id(), row.version(),
				new ListingDetailResponse.Source(row.source(), row.sourceUrl()), row.checkedAt(), row.refreshFailed(),
				row.manufacturer(), row.modelName(), row.trimName(), price, row.saleStatus(),
				new ListingDetailResponse.BasicInfo(row.modelYear(), row.mileageKm(), row.fuel(), row.trimName(),
						row.transmission(), row.color()),
				this.repository.photos(listingId), options, condition(row, this.repository.panels(listingId)));
	}

	private static ListingPageResponse.Item toItem(ListingRepository.SummaryRow row, Map<String, String> owned) {
		List<String> mainOptions = null;
		Integer optionCount = null;
		if (row.detailFetched()) {
			mainOptions = MainOptions.OPTION_IDS.stream().filter(owned::containsKey).map(owned::get).toList();
			optionCount = row.optionCount();
		}
		return new ListingPageResponse.Item(row.id(), row.version(), row.manufacturer(), row.modelName(),
				row.trimName(), row.modelYear(), row.mileageKm(), row.fuel(),
				new ListingPageResponse.Price(row.priceWon(), priceStatus(row.priceWon())), row.saleStatus(),
				row.thumbnailUrl(), mainOptions, optionCount);
	}

	private static ListingDetailResponse.Condition condition(ListingRepository.DetailRow row,
			List<ListingDetailResponse.Panel> panels) {
		// TODO(결정 필요): 수집기가 점검 부위(inspection_panel)와 점검 유무를 채우면 AVAILABLE/NONE 판단 규칙을 정한다.
		//  지금은 수리 부위가 수집된 경우만 AVAILABLE로 보고, 그 밖에는 status·exteriorRepairCount·panels를 null로 둔다
		//  (부위가 수집되지 않았는데 0건으로 내리면 "수리 없음 확인"으로 잘못 읽힌다).
		ListingDetailResponse.Inspection inspection = panels.isEmpty()
				? new ListingDetailResponse.Inspection(null, null, null)
				: new ListingDetailResponse.Inspection("AVAILABLE", panels.size(), panels);
		ListingDetailResponse.Insurance insurance = new ListingDetailResponse.Insurance(row.myDamageCount(),
				row.otherDamageCount());
		return new ListingDetailResponse.Condition(inspection, row.frameStatus(), row.accidentCount(), insurance);
	}

	private static String priceStatus(Long priceWon) {
		return (priceWon != null) ? "CONFIRMED" : "UNKNOWN";
	}

}
