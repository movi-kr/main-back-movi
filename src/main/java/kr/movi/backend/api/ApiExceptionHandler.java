package kr.movi.backend.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * API 오류 응답. 입력 오류는 400 + 필드별 오류 코드, 없는 매물은 404 {@code LISTING_NOT_FOUND}.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

	@ExceptionHandler(InvalidRequestException.class)
	ResponseEntity<ErrorResponse> invalidRequest(InvalidRequestException ex) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST)
			.body(new ErrorResponse("INVALID_REQUEST", ex.getErrors()));
	}

	@ExceptionHandler(NotFoundException.class)
	ResponseEntity<ErrorResponse> notFound(NotFoundException ex) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse(ex.getCode(), List.of()));
	}

	public record ErrorResponse(String code, List<FieldError> errors) {
	}

}
