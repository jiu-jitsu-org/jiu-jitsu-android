# 닉네임 설정 화면 · Android 재현 명세

iOS 기준 커밋은 `db056c28`이다. 회원가입의 최초 닉네임 설정과 MY의 닉네임 수정을 같은 화면으로 구현한다. 이 문서와 `assets/`를 함께 전달하면 원본 화살표와 서체를 바로 사용할 수 있다.

## 1. 모드와 화면 구성

| 구분 | 최초 설정 `initial` | 수정 `edit` |
| --- | --- | --- |
| 진입 경로 | 소셜 로그인 → 약관 동의 → 닉네임 설정 | MY → 닉네임 수정 |
| 헤더 | 왼쪽 뒤로가기 아이콘, 중앙 제목 없음 | 같은 아이콘, 중앙에 `닉네임 수정` |
| 첫 안내 | 어떻게 불러 드리면 될까요? | 어떻게 수정할까요? |
| 첫 입력 표시 | 닉네임을 입력해 주세요 | 기존 닉네임을 파란색으로 표시. 기존 값이 비어 있으면 플레이스홀더 |
| 하단 CTA | 확인 | 수정 |
| 진입 시 키보드 | 화면 전환 후 자동 표시 | 화면 전환 후 자동 표시 |
| 상단 뒤로가기 | 가입 중단 확인창 | MY로 복귀 |

화면은 상단부터 헤더 → 상태 안내 → 입력 → 가변 여백 → CTA 순으로 배치된다. SwiftUI의 `VStack(spacing: 0)`에 각 섹션의 여백이 지정되어 있다. 안내와 입력은 화면 정중앙을 기준으로 좌우 정렬하고, 세로 위치는 헤더 아래의 고정 간격으로 결정한다. 안내와 입력이 여러 줄이면 아래의 가변 여백이 줄어든다.

| 요소 | iOS 치수 · 정렬 | Android 재현 |
| --- | --- | --- |
| 루트 | 시스템 내비게이션 바 숨김. 세로 화면, 라이트 테마. 화면 자체에는 명시적 배경색이나 스크롤 컨테이너 없음 | 밝은 화면 위에 자체 헤더 배치. 기본 재현 배경은 시스템 라이트 배경인 `#FFFFFF` |
| 헤더 | 상단 안전 영역 직후, 높이 60 pt, 좌우 16 pt | 상단 시스템 인셋부터 60 dp. 수정 제목은 버튼 폭과 독립적으로 화면 중앙에 배치 |
| 헤더 제목 | 중앙 1줄, 헤더의 내부 좌우 여유 각 48 pt. 바깥 16 pt 포함 시 제목의 좌우 제한은 각 64 pt | 기존 Android 툴바의 기본 제목 위치를 덮어쓰고 가운데 정렬 |
| 뒤로가기 | 36 × 36 pt, R10, 헤더 시작에서 x=16 pt, y=12 pt. 안쪽 아이콘 24 × 24 pt, 가운데 배치 | 보이는 상자는 36 dp 유지. 접근성 이름 `뒤로 가기`. 터치 영역을 넓히는 경우 시각 치수는 유지 |
| 상태 안내 | 헤더 아래 위 여백 120 pt, 화면 좌우 30 pt, 아래 여백 8 pt. 가운데 정렬, 최대 2줄, 추가 행간 6.2 pt | 안내 텍스트 레이아웃 영역은 상단 인셋 + 180 dp에서 시작. 6.2 pt는 기존 줄 간격에 더해지는 값이므로 Android 총 `lineHeight`를 6.2 sp로 두지 않는다 |
| 입력 | 좌우 30 pt, 가용 폭 전체, 자연 줄바꿈에 따라 높이 증가. 투명 배경 | 보더, 밑줄, 채우기 색, 별도 라벨·글자 수 표시 없이 중앙 정렬된 편집 영역을 구현 |
| 가변 여백 | 안내·입력 아래와 CTA 사이를 `Spacer()`가 채움 | 기본 화면에서 안내와 입력을 고정 위치에 두고 남는 세로 공간을 CTA 위에 배치 |
| CTA | 좌우 각 12 pt, 버튼 높이 56 pt, R16, 하단 12 pt | 키보드가 표시되면 IME 상단, 숨겨지면 하단 시스템 안전 영역의 시작선에서 12 dp 위. 시스템 내비게이션 인셋과 IME 인셋은 겹쳐 적용 |
| 시스템 영역 | 앱의 시계·배터리와 홈 인디케이터는 OS가 렌더링. 로그인 경로는 파란 로그인 화면에서만 흰 상태바를 요청하고 닉네임에서는 색상 요청을 해제 | 흰 배경과 어두운 상태바 아이콘으로 시작해 기기 시스템 인셋에 맞춘다 |

좌표는 텍스트나 도형의 레이아웃 경계를 뜻한다. 글리프 위쪽 공백, 한글 기준선과 모서리 곡률은 네이티브 렌더러에 따라 차이가 날 수 있다. 예를 들어 가용 폭이 402라면 헤더 버튼은 x=16, 아이콘의 24 dp 캔버스는 x=22, 안내·입력 박스는 x=30부터 폭 342, CTA는 x=12부터 폭 378이다. 하단 사용 가능 경계를 `B`라 두면 버튼의 위쪽은 `B − 68`, 아래쪽은 `B − 12`다.

근거 · [화면 레이아웃](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingView.swift#L13), [TopHeader](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Header/TopHeader.swift#L33), [CTAButton](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Button/CTAButton.swift#L89), [로그인 상태바](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/Login/LoginView.swift#L56), [앱 설정](../../../JiuJitsuConnect/Project.swift#L103)

## 2. 서체와 색상

| 영역 | iOS 토큰 | Pretendard |
| --- | --- | --- |
| 상태 안내 · 플레이스홀더 · 입력 | `display1` | SemiBold 600, 30 pt |
| 헤더 제목 | `title3` | SemiBold 600, 18 pt |
| 하단 CTA · 확인창 두 버튼 | `buttonM` | SemiBold 600, 16 pt |
| 가입 중단 확인창 제목 | `title2` | SemiBold 600, 20 pt |
| 가입 중단 확인창 설명 | `bodyM` | Medium 500, 16 pt |

iOS의 SwiftUI 토큰은 `fixedSize`를 사용하고, UIKit 입력도 같은 OTF의 30 pt를 직접 지정한다. Android 비교 기준은 기본 글꼴 배율 1.0과 동일한 OTF다. 30/18/16/20 sp에서 시작하고, Material 기본 자간이나 추가 폰트 패딩이 들어가지 않도록 확인한다. 안내의 추가 행간과 입력 편집기의 자연 행간은 별도다. `includeFontPadding = false`는 Android 기본 상하 공백을 줄이기 위한 출발점이며, 최종적으로는 같은 문구의 줄바꿈과 기준선 위치를 비교한다.

| 화면 요소 | sRGB / Android ARGB | iOS 토큰 또는 구현 |
| --- | --- | --- |
| 화면 바탕 | `#FFFFFF` | 화면에 별도 fill 없이 시스템 라이트 배경 사용 |
| 상태 안내 전 상태 · 수정 헤더 제목 | `#292A2E` | `textfieldDisplay.default.title`, `header.text` → Gray-900 |
| 뒤로가기 상자 | `#E6F5FF` | `header.backButtonBackground` → Blue-50 |
| 뒤로가기 화살표 · 일반 입력 글자 · 입력 커서 | `#0091FF` | `header.backButtonIcon`, `textfieldDisplay.focus.text` → Blue-500-Primary |
| 첫 입력 전 플레이스홀더 | 흰 바탕에서 `#C6C6C9` | SwiftUI `Color.gray.opacity(0.5)`. iOS 26.2 캡처의 합성색 |
| 길이·문자·중복·금칙어 오류의 입력 글자 | `#9C9EA6` | `textfieldDisplay.default.placeholder` → Gray-300 |
| CTA 활성 배경 / 글자 | `#0091FF` / `#FAFAFA` | `cta.primary.bg/text` |
| CTA 누름 배경 / 글자 | `#007BE0` / `#FAFAFA` | `cta.primary.pressedBg/text` |
| CTA 비활성 배경 / 글자 | `#CECFD1` / `#83868F` | `cta.primary.disabledBg/disabledText` |
| 확인창 딤 | 검정, 알파 40% / `#66000000` | `dialog.dimBg` |
| 확인창 면 / 제목 / 설명 | `#FAFAFA` / `#292A2E` / `#70737C` | `dialog.containerBg/titleText/descriptionText` |
| 확인창 왼쪽 버튼 기본 / 누름 / 글자 | `#E6E7E8` / `#D7D8D9` / `#292A2E` | `button.neutral.defaultBg/pressedBg/defaultText` |
| 확인창 오른쪽 버튼 기본 / 누름 / 글자 | `#0091FF` / `#007BE0` / `#FAFAFA` | `button.filled.defaultBg/pressedBg/defaultText` |

오류에서도 안내 제목은 `#292A2E`다. 성공 시 입력과 커서는 기존의 파란색을 유지하고 안내 문구만 바뀐다. 앱 팔레트의 White는 `#FAFAFA`다. 이 색을 CTA 글자와 확인창 면에 사용한다.

근거 · [SwiftUI 서체](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Typography/Font%2B.swift#L52), [UIKit 서체](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Typography/UIFont%2BPretendard.swift#L17), [컴포넌트 색](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Color/Color%2BComponent.swift), [시맨틱 색](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Color/Color%2BSemantic.swift), [sRGB 에셋 값](../../../JiuJitsuConnect/Targets/DesignSystem/Resources/Colors.xcassets)

## 3. 입력과 키보드

| 상태 | 화면에 보이는 내용 | 커서 · 키보드 |
| --- | --- | --- |
| 첫 입력 이전 | 가운데에 `닉네임을 입력해 주세요`, 입력의 실제 값은 빈 문자열 | 화면에 들어오면 키보드를 요청하되 기본 커서 색은 투명. 빈 입력칸을 눌러 포커스하는 것만으로 플레이스홀더가 사라지지는 않음 |
| 한 글자 이상 입력 | 플레이스홀더가 사라지고 같은 위치에서 실제 편집 텍스트 표시 | 기본 편집 커서를 파란색으로 표시. 네이티브 편집과 선택 유지 |
| 입력한 값을 전부 지움 | 플레이스홀더를 다시 표시하지 않고 중앙에 파란 2 × 36 pt 직사각형 커서 | 이 커서의 표시 조건은 `isTextFieldActive && nickname.isEmpty`이고 IME 표시 여부와 독립적 |
| 배경 또는 여백 탭 | 이전 입력 내용과 표시 상태 유지 | 포커스를 해제하고 키보드 닫기. 입력 영역을 다시 누르면 키보드 표시 |
| CTA / 키보드 완료 | 동일한 제출 로직과 CTA 활성 조건 적용 | 일반 검증·중복 확인은 포커스를 그대로 유지. 키보드를 명시적으로 숨기는 흐름은 가입 중단 확인창과 일부 가입 오류 |

입력은 하나의 `UITextView`가 편집과 렌더링을 모두 담당한다. 좌우·상하 컨테이너 인셋과 줄 안쪽 패딩은 0이며, 스크롤 없이 가용 폭에 맞춰 중앙 정렬로 자연 줄바꿈하고 높이가 늘어난다. 메시지의 최대 2줄 제한과 달리 입력에는 줄 수 제한이 없다. 입력 길이와 문자는 제출 시 검사하므로 입력 도중 12자에서 잘라내거나 이모지·공백·특수문자를 걸러내지 않는다. 줄이 바뀌면 커서와 선택 위치도 같은 편집기의 마지막 글자 또는 실제 선택 위치에 따라야 한다.

Return의 교체 문자열이 정확히 LF(`\n`)이면 입력에 삽입하지 않고 CTA와 같은 이벤트를 보낸다. 여러 글자를 붙여넣으면서 LF가 포함되면 LF만 제거해 선택 범위에 넣는다. 일반 입력 중에는 선택 범위와 한글 IME 조합을 유지하고, 바인딩 갱신 시 같은 값을 다시 대입하지 않는다. iOS 키보드의 `.done` 이외에는 이 컴포넌트가 키보드 유형, 자동 교정, 대문자 전환 등을 별도로 지정하지 않는다.

화면은 `onAppear`에서 포커스를 요청하고, 편집기는 뷰가 윈도우에 올라간 뒤 이를 적용한다. 내비게이션 전환이 진행 중이면 전환 완료 시점에 포커스해 키보드가 아래에서 올라오게 한다. Android에서도 화면 진입 애니메이션이 끝난 뒤 포커스를 요청한다. 키보드 높이, 후보 줄, 완료 키 아이콘과 애니메이션을 그림으로 복제할 필요는 없으며, Android IME 모양을 사용해 콘텐츠와 CTA의 상대 위치를 맞춘다.

근거 · [입력과 커서 표시 분기](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingView.swift#L77), [편집기 구현](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/TextField/MultilineTextField.swift#L47), [Return과 붙여넣기](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/TextField/MultilineTextField.swift#L100), [포커스 전환](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/TextField/MultilineTextField.swift#L141)

## 4. 안내 문구와 CTA 상태

표의 `<br>`은 iOS 원문에 들어 있는 개행이다. 나머지 안내는 가용 너비에서 자동으로 줄이 바뀔 수 있다.

| 상태 | 화면 안내 | 입력 글자색 | CTA |
| --- | --- | --- | --- |
| `idle` 최초 | 어떻게 불러 드리면 될까요? | 파랑 | 활성. 빈 입력이어도 첫 제출 가능 |
| `idle` 수정 | 어떻게 수정할까요? | 파랑 | 활성 |
| `available` | 사용할 수 있는 닉네임이에요 | 파랑 | 검사 통과 시 활성 상태 유지. 최종 요청을 보내면 응답 대기 중 비활성 |
| `unavailable` | 이미 사용 중인 닉네임이에요 | 회색 | 비활성 |
| `invalidLength` · `invalidCharacters` | 한글/영문/숫자,<br>2~12자로 작성해 주세요 | 회색 | 비활성 |
| `forbiddenWord` | 사용할 수 없는 단어가<br>들어 있어요 | 회색 | 비활성 |
| `saveFailed` 수정 | 잠시 문제가 생겼어요.<br>다시 시도해 주세요 | 파랑 | 활성. 재시도 시 중복 확인부터 |
| `networkError` 최초 | 어떻게 불러 드리면 될까요? | 파랑 | 재시도 가능. 일부 가입 응답 불명확 실패는 `available` 문구로 복구 |

1. CTA 또는 Return을 눌렀을 때 길이 2~12자를 먼저 검사하고, 이어서 완성형 한글 `가–힣`, 영문 A–Z/a–z, 숫자 0–9를 검사한다. iOS 길이는 Swift `String.count`이므로 Android에서도 문자 길이를 판단할 때 사용자에게 보이는 글자 단위와 UTF-16 코드 유닛을 구분한다. 예를 들어 `가`만 제출하면 길이 오류, `가_`를 제출하면 문자 오류다.
2. 수정 모드에서 유효한 기존 닉네임과 동일한 값이면 중복 확인 없이 화면을 닫는다. 그 외에는 첫 제출로 중복 확인을 요청한다. 중복 확인 중 CTA는 활성 상태이고 별도 스피너는 없다. 같은 값으로 다시 요청하면 이전 중복 확인을 교체하고, 입력이 바뀌면 진행 중인 확인을 취소한다.
3. 중복 확인에 통과하면 안내만 바뀌고 버튼 이름은 그대로 `확인` 또는 `수정`이다. 같은 값을 한 번 더 제출하면 가입 또는 수정 최종 요청을 보낸다. 이 시점에 CTA를 비활성화한다. 최초 가입 요청 동안에는 입력을 바꿔도 CTA와 뒤로가기 동작이 잠긴다. 수정 모드는 텍스트를 바꾸면 CTA가 다시 활성화될 수 있으며, 뒤로가기도 동작한다.
4. 오류나 성공 안내가 보일 때 입력값을 바꾸면 즉시 `idle` 문구와 파란 글자색으로 복귀하고 확인된 닉네임을 폐기한다. 길이·문자·중복·금칙어 오류로 비활성화된 CTA도 다시 활성화된다. 취소되었거나 다른 입력값에 대한 응답은 현재 화면에 표시하지 않는다.
5. 가입 일시 오류는 키보드를 닫고 로그인 상위 화면의 공통 오류 토스트를 사용한다. 실패 토스트는 하단 패딩 72 pt, 좌우 24 pt로 배치한다. 문구는 오류에 따라 `연결이 불안정해요`, `서버 응답이 늦어요. 잠시 후 다시 시도해 주세요`, `잠시 문제가 생겼어요. 다시 시도해 주세요` 등이다. 세션 만료나 가입 완료 가능성이 확인되면 로그인 흐름을 초기화하고 각각 `시간이 지나 가입이 중단됐어요. 다시 로그인해 주세요`, `가입이 이미 끝났을 수 있어요. 같은 계정으로 다시 로그인해 주세요`를 표시한다. 가입 성공은 가입 완료 화면으로, 수정 성공은 MY로 돌아가 `닉네임을 수정했어요` 토스트를 표시한다.

iOS 구현은 `^[a-zA-Z0-9가-힣]*$`와 Foundation의 `.caseInsensitive`를 조합한다. Android에서 검증 호환성을 맞출 때는 정규식 엔진의 대소문자 접기 차이도 확인한다. Foundation에서는 `K1`과 `ſ1`도 일치함을 확인했다.

공통 토스트를 함께 옮길 경우 오류는 빨간 원(`#FF1D0D`)과 흰 X, 안내는 옅은 회색 원과 짙은 정보 표시, 수정 성공은 하늘색 원(`#5CB8FF`)과 짙은 체크를 사용한다. 아이콘 캔버스는 20 pt, 아이콘과 문구 사이 12 pt, 컨테이너는 `#292A2E`에 R20, 최소 높이 58 pt, 문구는 Pretendard Medium 14 pt / `#FAFAFA`다. 이 흐름의 토스트는 기본 2초 유지되며, 16 pt 아래·0.96배에서 500 ms 스프링으로 나타나고 8 pt 아래로 이동하면서 200 ms에 사라진다.

근거 · [입력 리듀서와 제출](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingFeature.swift#L135), [오류 처리](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingFeature.swift#L377), [정확한 문구와 색상](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingFeature.swift#L471), [가입 오류 문구](../../../JiuJitsuConnect/Targets/Presentation/Sources/Error/DomainErrorMapper.swift#L77), [가입 상위 화면의 토스트](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/Login/LoginFeature.swift#L207), [수정 완료 토스트](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/MyProfile/MyProfileFeature.swift#L602), [공통 토스트 UI](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Toast/ToastView.swift#L44)

## 5. 가입 중단 확인창

최초 설정에서 왼쪽 화살표 또는 iOS의 가장자리 뒤로가기 제스처를 시도하면 먼저 IME를 닫고, 화면 위에 중앙 정렬된 커스텀 확인창을 띄운다. `그만두기`는 진행 중인 중복 확인을 취소하고 로그인 흐름을 정리한다. `계속하기`는 기존 입력을 유지하고 키보드를 다시 열어 준다. 바깥 딤 탭으로 닫히지 않는다. 수정 모드의 뒤로가기는 확인창 없이 복귀하고 가장자리 제스처도 사용할 수 있다.

| 요소 | iOS 명세 |
| --- | --- |
| 제목 | `가입을 그만둘까요?`, 왼쪽 정렬, 최대 2줄 |
| 설명 | `지금 그만두면 처음부터 다시 가입해야 해요.`, 왼쪽 정렬, 최대 3줄, 추가 행간 4 pt |
| 딤과 카드 | 화면 전체 검정 40% 딤. 카드 좌우 각 27.5 pt, R20, 내부 패딩 20 pt. 별도 그림자 없음 |
| 세로 간격 | 제목 → 설명 8 pt, 설명 → 버튼 행 16 pt(기본 간격 8 pt + 행의 상단 패딩 8 pt) |
| 버튼 행 | 왼쪽 `그만두기` 중립 버튼, 오른쪽 `계속하기` 파란 버튼. 같은 폭, 사이 8 pt, 높이 51 pt, R15 |
| 버튼 내부 | 좌우 각 28 pt 패딩, 라벨 가운데 정렬 |

Android에서는 최초 모드의 상단 화살표와 시스템 Back이 같은 중단 로직으로 이어지게 한다. IME가 시스템 Back을 먼저 소비할 수 있으므로 첫 Back으로 IME만 닫히고, 이후 닫힌 상태에서 누르면 가입 중단 확인창을 여는지를 함께 검증한다. 수정 모드에서는 일반 복귀로 처리한다. 확인창이 떠 있는 상태에서의 시스템 Back UX는 Android 프로젝트의 공통 모달 정책에 맞춘다.

근거 · [확인창 구성과 제스처 연결](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingView.swift#L28), [확인창 레이아웃](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Alert/AppAlertView.swift#L16), [확인창 버튼 스타일](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Button/AppButtonStyle.swift#L87), [중단·계속 상태 전환](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingFeature.swift#L236)

## 6. 애니메이션

| 대상 | iOS 동작 | Android 구현 기준 |
| --- | --- | --- |
| 빈 활성 커서 | 시작 시 투명. 500 ms마다 표시 상태를 뒤집고 알파 0 ↔ 1을 `easeInOut` 100 ms로 보간. 한 주기 1초 | 빈 활성 분기가 있을 때만 실행하고 분기에서 나가면 취소. 다시 생성되면 투명부터 시작 |
| 입력 중 네이티브 커서 | 기본 편집기의 깜빡임·캐럿 이동, 파란 tint | 편집기 자체 동작 사용. 빈 활성 상태에서 커스텀 커서와 겹쳐 두 줄로 보이지 않게 처리 |
| 하단 CTA 누름 | 배경색 전환 `easeInOut` 100 ms | 배경색만 변경. 추가 리플·고도·축소 효과 없이 재현 |
| 하단 CTA 활성 변경 | 색 전환 `easeInOut` 200 ms | 레이블과 배경을 상태에 맞게 보간 |
| CTA 제목 전환 | 공용 버튼은 제목 ID 변경 시 200 ms `easeInOut` opacity transition 정의 | 이 화면에서는 모드별 제목이 고정되어 검증 과정에서 레이블 애니메이션이 발생하지 않음 |
| 안내·입력 색 변경 | 화면 코드에 별도 안내 전환이나 오류 흔들림 애니메이션 없음 | 상태 변경 즉시 업데이트 |
| 가입 중단 확인창 | 나타남·사라짐 전체 opacity `easeInOut` 200 ms. 내부 버튼 폭 등 레이아웃 애니메이션 차단 | 딤과 카드 함께 페이드. 카드 스케일·이동 없이 고정 |
| 확인창 버튼 누름 | 색 변경 `easeOut` 150 ms | CTA 100 ms와 구분 |
| 화면 진입·키보드 | 화면 진입은 내비게이션, 키보드 이동은 OS 전환을 따름 | 로컬 타이머로 키보드 위치를 흉내 내지 않고 실제 IME 인셋 반영 |

근거 · [커서](../../../JiuJitsuConnect/Targets/Presentation/Sources/Features/NicknameSetting/NicknameSettingView.swift#L124), [CTA](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Button/CTAButton.swift#L74), [확인창 전환](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Alert/View%2BAppAlert.swift#L15), [확인창 버튼 전환](../../../JiuJitsuConnect/Targets/DesignSystem/Sources/Component/Button/AppButtonStyle.swift#L37)

## 7. 전달 리소스

`assets/android-res/`의 네 디렉터리는 Android 모듈의 `src/main/res/` 아래에 합친다. 파일명은 Android 리소스 규칙에 맞춰 변경했고 파일 내용은 iOS 원본과 같다. 라이선스는 프로젝트의 서드파티 고지에 포함한다.

| 리소스 | 적용 |
| --- | --- |
| [화살표 24 × 24 px, mdpi](assets/android-res/drawable-mdpi/ic_nickname_arrow_left.png) | `R.drawable.ic_nickname_arrow_left` |
| [화살표 48 × 48 px, xhdpi](assets/android-res/drawable-xhdpi/ic_nickname_arrow_left.png) | 동일 이름의 고밀도 리소스 |
| [화살표 72 × 72 px, xxhdpi](assets/android-res/drawable-xxhdpi/ic_nickname_arrow_left.png) | 동일 이름의 고밀도 리소스 |
| [Pretendard SemiBold](assets/android-res/font/pretendard_semibold.otf) | `R.font.pretendard_semibold`, 600 |
| [Pretendard Medium](assets/android-res/font/pretendard_medium.otf) | `R.font.pretendard_medium`, 500 |
| [Pretendard OFL 전문](assets/Pretendard-OFL.txt) | Pretendard 배포 고지 |

화살표는 알파 마스크를 가진 iOS 템플릿 에셋이다. 24 dp 프레임에 넣고 파란색 `#0091FF`를 입힌다. 옅은 파란 배경은 별도의 36 dp 도형으로 그린다. 플랫폼 기본 화살표는 획·끝점·내부 여백이 달라질 수 있다. 커서, 버튼, 딤, 카드에는 별도 이미지가 필요하지 않다.

근거 · [원본 화살표 에셋](../../../JiuJitsuConnect/Targets/DesignSystem/Resources/Assets.xcassets/Common/Icon/arrow-left.imageset/Contents.json), [원본 폰트 폴더](../../../JiuJitsuConnect/Targets/DesignSystem/Resources/Fonts), [폰트 라이선스 원문](../../../JiuJitsuConnect/Licenses/manual/Pretendard.txt)

## 8. iOS 렌더 캡처

iPhone 17 Pro, iOS 26.2, 논리 화면 402 × 874 pt, 3×(1206 × 2622 px)에서 캡처했다. 현재 `NicknameSettingView`와 공용 컴포넌트, 원본 서체·화살표·색상을 임시 미리보기 앱에서 렌더링했다. 가입·수정 및 서버 응답 상태는 미리보기에서 주입했으며, 키보드는 시뮬레이터의 한글 IME다. 프로덕션 로그인·서버 연동과 Android 앱 동작은 이 캡처의 검증 범위 밖이다.

| 캡처 | 비교할 항목 |
| --- | --- |
| [최초 진입 · 키보드 표시](reference/initial-keyboard.png) | 플레이스홀더, 숨겨진 기본 커서, IME 상단 CTA |
| [최초 화면 · 키보드 숨김](reference/initial-hidden.png) | 같은 안내·입력 위치, 하단 안전 영역 위 CTA |
| [닉네임 입력 · 키보드 표시](reference/input-keyboard.png) | 실제 입력과 끝점의 파란 캐럿, 한글 IME와 완료 키 |
| [길이 오류](reference/invalid.png) | 두 줄 안내, 회색 입력, 비활성 CTA |
| [사용 가능](reference/available.png) | 파란 입력, 활성 CTA, 성공 문구 |
| [수정 모드](reference/edit.png) | 가운데 헤더 제목과 기존 닉네임, `수정` CTA |
| [긴 영문 줄바꿈](reference/wrap.png) | 마지막 글자와 커서가 같은 둘째 줄로 이동 |
| [가입 중단 확인창](reference/dialog.png) | 전체 딤, 중앙 카드, 회색·파란 버튼의 순서와 배치 |

CTA의 중앙부 픽셀을 기준으로, 화면 위쪽을 `y=0`으로 두면 키보드 표시 시 버튼은 `y=471`부터 `527` pt 직전, 키보드 숨김 시 `y=772`부터 `828` pt 직전이다. 이 예에서 하단 기준선은 각각 `539` pt와 `840` pt다. 기기 좌표를 고정값으로 사용하지 않고 56 pt 높이와 하단 12 pt 간격을 재현한다. 배경 `#FFFFFF`, 안내 `#292A2E`, 뒤로가기 상자 `#E6F5FF`, 활성 CTA `#0091FF`, 비활성 CTA `#CECFD1`도 캡처에서 확인했다.

## 9. Android 구현과 비교 검증

Compose 기반이라면 폭을 채우는 자체 헤더와 하단 버튼에 기존 디자인 시스템을 적용하고, 중앙 입력에는 `BasicTextField` 계열의 단일 편집기를 사용한다. 일반 키보드 입력과 줄바꿈 가능한 텍스트 레이아웃을 함께 유지하면서 Done과 LF 붙여넣기 동작을 따로 처리한다. 사용하는 버전에서 여러 줄과 Done 조합이 원하는 키보드 동작을 제공하지 않으면 커스텀 `EditText`를 연결해 같은 측정을 유지한다.

상태 모델에서 최초 설정/수정 모드, 입력 활성화 여부, IME/포커스, 검증 상태, 확인된 닉네임, 최종 요청 여부를 독립적으로 관리한다. 메시지와 색상은 검증 상태에서, 플레이스홀더와 커서는 값 및 활성화 상태에서 파생한다. 레이아웃의 시스템 바·IME 인셋은 한 계층에서 소유한다. 예를 들어 스크린 루트에 시스템 바 인셋을 적용했다면 하단은 이미 소비된 인셋을 감안해 IME만 추가한다.

| 비교 시나리오 | 일치 기준 |
| --- | --- |
| 최초 진입, 키보드 열림 | 헤더 제목 없음. 플레이스홀더와 파란 `확인`. CTA 아래 12 dp 뒤에 IME |
| 첫 입력 전 IME 닫기·열기 | 플레이스홀더 유지, 기본 커서 숨김. CTA가 인셋 경계에 따라 이동 |
| 한 글자 입력 후 전부 삭제 | 플레이스홀더 대신 중앙 2 × 36 dp 커서. 키보드가 닫혀도 깜빡임 |
| 좁은 폭 320–360 dp와 긴 입력 | `WWWWWWWWWWWW` 등으로 자동 줄바꿈, 입력과 실제 커서 끝점 일치, 안내와 CTA 겹침 확인 |
| 한글 조합·붙여넣기 | 조합 중 텍스트와 선택 위치 보존, `가\n나` 붙여넣기 → `가나`, Return으로 개행 삽입 없이 제출 |
| 길이·형식·중복·금칙어 | 안내, 회색 입력, 비활성 CTA. 한 글자를 바꾸면 즉시 기본 안내와 파란 입력 복귀 |
| 사용 가능 → 최종 확인 | 성공 문구에서도 같은 버튼 이름. 두 번째 제출에서 비활성화, 스피너 없음 |
| 수정 진입과 기존 값 제출 | `닉네임 수정` 헤더, 기존 입력, `수정` 표시. 변경 없이 제출하면 MY 복귀 |
| 수정 요청 일시 오류 | 두 줄 문구와 파란 입력, 파란 CTA, 제자리에서 재시도 |
| 최초 모드 가입 중단 | 딤과 카드 페이드 200 ms, 왼쪽 `그만두기`, 오른쪽 `계속하기`. 계속하면 입력 보존 및 IME 복구 |

권장 검증 방식은 네트워크와 독립적으로 검증 상태를 주입할 수 있는 Android 미리보기를 만들어 기본 배율에서 상태별 스크린샷을 비교하는 것이다. 같은 화면 폭으로 헤더·CTA·확인창 경계와 안내 줄바꿈을 먼저 맞춘 뒤, 실기기에서는 한글 조합과 키보드 인셋 움직임을 확인한다.
