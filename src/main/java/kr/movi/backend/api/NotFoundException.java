package kr.movi.backend.api;

/**
 * 대상이 없거나 보여줄 수 없는 상태(404). 응답 본문의 {@code code}로 이유를 알린다.
 */
public class NotFoundException extends RuntimeException {

	private final String code;

	public NotFoundException(String code) {
		super(code);
		this.code = code;
	}

	public String getCode() {
		return this.code;
	}

}
