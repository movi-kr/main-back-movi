package kr.movi.backend.listing;

import java.util.List;

/**
 * 목록 카드에 보여줄 주요 옵션.
 */
final class MainOptions {

	// TODO(결정 필요): 주요 옵션을 고르는 기준. 지금은 임시로 고른 공통 옵션 4개를 고정해 두고,
	//  매물이 가진 것만 이 순서대로 보여준다. (KB차차차 매핑(V4)이 있어 실제 데이터에 나오는 옵션 중에서 골랐다)
	static final List<String> OPTION_IDS = List.of("navigation", "surround_view", "vent_front", "sunroof");

	private MainOptions() {
	}

}
