package kr.movi.backend.listing;

/**
 * 목록 정렬. 정렬값이 같으면 listingId 오름차순.
 */
public enum ListingSort {

	/**
	 * 기본 정렬(등록순).
	 */
	// TODO(결정 필요): "등록순"의 기준. 지금은 listingId 오름차순(먼저 수집된 매물부터)으로 둔다.
	//  최신 등록순(내림차순)이나 created_at 기준으로 바꾸면 커서 조건(ListingRepository)도 함께 바꾼다.
	DEFAULT,

	/**
	 * 가격 낮은 순. 가격 미확인(null) 매물은 맨 뒤.
	 */
	PRICE_ASC

}
