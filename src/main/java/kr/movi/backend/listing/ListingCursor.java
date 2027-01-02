package kr.movi.backend.listing;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 커서: 이전 페이지 마지막 항목의 정렬값과 id. 클라이언트에는 불투명한 문자열(Base64URL)로 준다.
 * <p>
 * 형식(인코딩 전): {@code v1:<정렬>:<가격 또는 빈 값>:<id>}. 정렬이 다른 요청에 쓴 커서는 받지 않는다.
 */
public record ListingCursor(ListingSort sort, Long priceWon, long id) {

	private static final String VERSION = "v1";

	public static ListingCursor after(ListingSort sort, Long priceWon, long id) {
		return new ListingCursor(sort, sort == ListingSort.PRICE_ASC ? priceWon : null, id);
	}

	public String encode() {
		String raw = VERSION + ":" + this.sort.name() + ":" + (this.priceWon == null ? "" : this.priceWon) + ":"
				+ this.id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * @return 해석한 커서, 형식이 틀리면 {@code null}
	 */
	public static ListingCursor decode(String value) {
		try {
			String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
			String[] parts = raw.split(":", -1);
			if (parts.length != 4 || !VERSION.equals(parts[0])) {
				return null;
			}
			ListingSort sort = ListingSort.valueOf(parts[1]);
			Long price = parts[2].isEmpty() ? null : Long.parseLong(parts[2]);
			long id = Long.parseLong(parts[3]);
			if (id <= 0 || (price != null && (price < 0 || sort != ListingSort.PRICE_ASC))) {
				return null;
			}
			return new ListingCursor(sort, price, id);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

}
