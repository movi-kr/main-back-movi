package kr.movi.backend.api;

import java.util.List;

/**
 * 입력 오류(400). 한 번에 찾은 필드 오류를 모두 담는다.
 */
public class InvalidRequestException extends RuntimeException {

	private final List<FieldError> errors;

	public InvalidRequestException(List<FieldError> errors) {
		super("invalid request: " + errors);
		this.errors = List.copyOf(errors);
	}

	public List<FieldError> getErrors() {
		return this.errors;
	}

}
