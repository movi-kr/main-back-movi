package kr.movi.backend.api;

/**
 * 입력 오류 한 건: 어느 파라미터가 어떤 이유로 잘못됐는지.
 * <p>
 * 코드: {@code INVALID_FORMAT}(형식 오류), {@code INVALID_VALUE}(허용되지 않는 값), {@code OUT_OF_RANGE}(범위·길이 초과),
 * {@code MIN_GREATER_THAN_MAX}(최소가 최대보다 큼), {@code UNKNOWN_OPTION}(없는 공통 옵션 ID).
 */
// TODO(결정 필요): 오류 코드 이름을 API 테크 스펙 원문의 오류 코드 표와 맞춘다.
public record FieldError(String field, String code) {

	public static final String INVALID_FORMAT = "INVALID_FORMAT";

	public static final String INVALID_VALUE = "INVALID_VALUE";

	public static final String OUT_OF_RANGE = "OUT_OF_RANGE";

	public static final String MIN_GREATER_THAN_MAX = "MIN_GREATER_THAN_MAX";

	public static final String UNKNOWN_OPTION = "UNKNOWN_OPTION";

}
