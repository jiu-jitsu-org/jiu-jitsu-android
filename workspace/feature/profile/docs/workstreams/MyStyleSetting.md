# 최애 스타일 설정 화면 Android 이식 준비

2026-12-08 양쪽 작업 트리의 구현 기준. 대상은 내 프로필에서 여는 단일 수정과 세 단계 등록이다. Android의 핵심 변경은 **단계마다 최애 하나를 편집하고, 저장된 특기는 보존하며, 선택 상태에 따라 빈 카드와 회전 무대를 전환하는 것**이다. Android 설정 화면은 아래 기준으로 이식했다. 디버그 앱 빌드까지 확인하며, 실기기에서의 프레임·터치 감각 및 서버 저장 결과는 후속 검수 대상이다.

## 저장과 화면 이동

iOS의 MyStyleSettingFeature는 후보 목록을 로컬 enum에서 만들고 선택을 메모리에 유지한다. 완료 시 분류·기존 특기·최애의 raw value를 부모 MyProfileFeature로 보낸다. 부모가 프로필과 비교해 실제 변경만 저장한다. Android도 후보 목록 API를 추가할 필요가 없다. ModifyMyStyleViewModel은 CommunityRepository의 프로필 캐시가 비었을 때 GET /api/community/profile을 호출하며 쓰기는 같은 경로의 POST다.

| 단계 | profileRequestType | 보존할 키 | 편집할 키 | 그림 종류 |
|---|---|---|---|---|
| 포지션 | POSITION | bestPosition | favoritePosition | top, guard |
| 기술 | TECHNIQUE | bestTechnique | favoriteTechnique | escape, guard_pass, sweep, takedown |
| 서브미션 | SUBMISSION | bestSubmission | favoriteSubmission | arm_lock, leg_lock, choke |

그림 이름은 로컬 자원 식별자다. 요청 값은 기존 모델의 enum 매핑을 사용한다. iOS의 PostCommunityProfileRequestDTO는 프로필에서 여러 필드를 채우고 합성 Codable은 nil 키를 생략한다. Android의 ProfileUpdateJsonAdapterFactory는 해당 섹션에서 해제한 favorite 키에 명시적 null을 쓴다. 두 직렬화 방식이 다르므로 Android 어댑터는 유지하고, 해제 후 새 GET에서도 해제가 유지되는지를 통합 검증한다. 이 분석에서 서버는 호출하지 않았다.

| 입력 | iOS 동작 | Android 작업 |
|---|---|---|
| 선택·해제 | 같은 카드 재선택은 무효. ‘없음’만 해제. 없음도 완료 가능 | select의 재탭 토글 제거. 미선택일 때 첫 옵션을 보여 주는 preview 대체 |
| 완료 | 무변경이면 POST 없이 수정 닫기 또는 다음 단계. 변경이면 응답 성공 후 이동 | selectedTab, bestEdited, 특기→최애 완료 분기 제거. 저장 시 원래 best를 전달하고 중복 요청 차단 |
| 등록 | 포지션→기술→서브미션. 매 단계 독립 저장. 뒤로는 2·3단계에서 이전 단계의 저장값 복원. ‘나중에’는 흐름 종료, 저장된 항목 안내 | type=all을 등록 모드로 유지. 이전 단계와 취소 이벤트 분리. Toolbar와 시스템 뒤로가기 연결 |
| 수정·실패 | 수정에 ‘나중에’ 없음. 저장 중 선택·완료·툴바 잠금. 실패하면 선택 유지, 잠금 해제, CTA 위 120pt에 ‘저장하지 못했어요. 다시 시도해 주세요’ | 초기 GET 실패의 재시도와 POST 실패의 완료 재시도 구분. 화면을 이미 닫은 뒤 온 성공 응답은 프로필에만 반영 |

## 화면과 이미지

Android의 CoolGray25 배경, 특기/최애 SegmentedPositionTabBar, 262:394 DraggableFlipCard와 기존 인디케이터를 교체한다. iOS는 어두운 전면 배경 위에 흰색 ‘최애 포지션/기술/서브미션’ 제목(17 SemiBold), 36×36 뒤로 버튼을 둔다. 등록 전용 ‘나중에’는 높이 32, #14092A 45% 바탕과 흰색 18% 테두리다. 하단 파란 CTA는 ‘{분류} 설정 완료’, 높이 51, 좌우 20, 하단 8이다. 아래 치수는 iOS pt 기준이며 Android의 기준 도형은 dp, 텍스트는 sp로 옮긴다.

- 큰 카드 250×450, 모서리 38, 두께 4.6. 흰 앞면의 상단 5에 240×240 그림(모서리 33)을 두고 아래에 CookieRun Black 29의 전체 이름과 Pretendard Medium 12.5 설명을 놓는다. 뒷면은 #232323, 안쪽 선은 흰색 17%. 중앙 그림은 포즈별 characterBox로 정렬하고 분류·이름과 하단 OSS 로고(56×20)를 얹는다.
- 빈 카드는 양면 모두 먹색이다. 분류, ‘선택하기’, 흰색 14%의 큰 +, 하단 로고를 그린다. 아래 줄은 ‘없음’부터 시작하며 나머지는 짧은 제목만 그린다. 일반 칩은 흰 면과 #111111 글자, 없음은 먹색 면이다. 줄 높이 120, 간격 8, 좌우 36, 하단 16. 선택 칩 73.53×88, 나머지 55×65, 비선택 불투명도 0.3. 들어가면 가운데 정렬하고 넘치면 가로 스크롤한다.
- 띠별 카드 측면색 / 후광색은 흰띠 #E4E6EE / #D9E2FF, 파란띠 #2F6BFF / #4A86FF, 보라띠 #8A4DFF / #B07BFF, 갈띠 #A5602F / #E09A5C, 검은띠 #D7192E / #FF3B4E. 띠 누락 시 흰띠를 쓴다.
- 전달 위치는 [profile drawable-nodpi](../../src/main/res/drawable-nodpi)다. iOS DesignSystem의 MyProfile/VelvetCard 원본 45장은 profile_velvet_card_{띠}_{그림}.jpg, VelvetStage 원본 5장은 profile_velvet_stage_{띠}.jpg다. 기존 profile_velvet_{띠}_{그림}.jpg 45장은 VelvetCardSmall과 바이트가 같은 프로필 요약용이다. 설정의 큰 카드에는 새 원본을 매핑한다. 작은 선택 칩에는 JPEG가 필요 없다. 로고는 기존 my_style_logo.xml, 화살표는 ic_gray_left_back_button, 제목은 기존 cookie_run_black을 재사용할 수 있다.

## 애니메이션 구현 기준

| 상황 | 시간과 기하 | Compose 구현 포인트 |
|---|---|---|
| 기존 선택으로 단계 진입 | 1.6초, cubic ease-out인 1−(1−t)³. 중앙 Y축 −720°→0°, 크기 0.35→1, 아래 160→0, alpha=min(1,3t). 측면은 25% 경과 후 등장 | Swift 주석에는 세 바퀴라고 적혀 있으나 실행 상수 introTurns는 720°다. 단계별 진입 시점과 선택 변경 시점을 구분 |
| 빈 카드 등장과 탭 | 빈 카드 한 바퀴 0.95초, Bézier(0.33,1,0.68,1). 후광 0.85→0.45를 0.6초에 감쇠. 탭은 선택 없이 아래 줄만 1.08배·밝기 1로 강조. 시작 0.2초, 탭 기준 1.2초 뒤 0.3초 해제 | 재탭 시 타이머 재시작. 선택·화면 이탈 시 취소. TalkBack으로 ‘아래 줄에서 카드를 골라 주세요’ 안내 |
| 없음↔선택 | 새 카드는 누른 슬롯에서 alpha 0으로 출발. 이전 카드는 제자리에서 0.9배로 사라짐. spring 0.5초, bounce 0.15. 빈 상태에서 처음 고른 기술은 0.95초 한 바퀴 | 두 중심을 같은 좌표계에서 측정. 중심 차를 무대 축척으로 나누고 시작 배율은 칩 폭 / 실제 카드 폭. 크기 적용 후 이동. 접기·스크롤 후 좌표 갱신 |
| 선택 A→B | 무대를 유지하고 슬롯 위치에 stiffness 110, damping ratio 0.72. 새 중앙은 한 바퀴 0.95초, 최대 위로 10·앞으로 40·크기 +5%. 후광 불투명도는 0.4 × 애니메이션 값. 선택 시 0.85를 0.12초 유지 후 0.45로 복귀 | 전체 화면 전환을 걸지 않는다. 슬롯 간격 292, 옆 깊이 210, 기울기 32°, 연보라(#E9E4F5) 가림 최대 38%. 칩 크기·라벨 위치에는 response 0.3초, damping 0.7 |
| 회전·조명 | 중앙 평상시 20°/초. 원근 1100, 기준 Y −29.5. 옆면과 앞뒤 반사광은 회전각을 공유. 바닥 그림자 폭 배율 0.35+0.65×abs(cosθ) | 한 프레임 시계에서 위치·각도·빛을 계산. dt 상한 50ms. 가까운 슬롯만 조명을 그리고 비가시·정지 시 프레임 루프 중단 |
| 손 조작 | 중앙 가로 드래그 0.75°/pt, 손을 뗀 속도×0.75를 ±1440°/초로 제한. 60°/초 초과 시 방향 갱신, 감쇠율 3. 회전 중 탭(이동 ≤6)은 가까운 180° 면에서 0.5초 정착, 다시 탭하면 재개 | 중앙 드래그와 옆 카드 탭/가로 스와이프(거리 >30)를 구분. 세로 제스처는 부모 스크롤에 양보. 처음 1.6초에는 옆 카드 선택 제한 |
| 배경과 동작 줄이기 | #140A22 위 띠별 무대 이미지를 22초 왕복 확대·이동, 홀로그램 각도는 40초 선형 한 바퀴. 좌상단 조명·하단 그늘 추가 | 모션 축소 시 배경 이동·자동 회전 중단. 빈 카드 교체는 0.2초 페이드, 줄 강조는 밝기만 변경. 접근성 동작으로 뒤집기·선택 제공 |

## Android 작업 순서와 폴더블 검수

1. [ModifyMyStyleViewModel](../../src/main/java/kr/bjj_oss/profile/viewmodel/ModifyMyStyleViewModel.kt)에 단계·모드·원본값·편집값·띠·저장 상태를 모은다. SavedStateHandle에서 단계와 명시적 해제까지 복원하고 구버전 styleTab과 특기 편집 초안은 새 저장 명령에 사용하지 않는다. 무변경/변경/실패 각각의 이동과 요청 수부터 단위 검증한다.
2. [ModifyMyStyleScreen](../../src/main/java/kr/bjj_oss/profile/screen/ModifyMyStyleScreen.kt)은 이벤트와 레이아웃을 연결한다. feature/profile 아래에 무대, 카드 양면, 선택 줄을 두고 회전 물리와 슬롯 좌표는 UI가 소유한다. 문자열 리소스에 단계별 제목·짧은 이름·접근성 동작을 연결한다. 앱 내비게이션에서 상태 바 아이콘 대비와 뒤로 동작을 확인한다.
3. 실제 창의 인셋과 CTA를 제외한 높이 H에서 카드 배율은 기본 min(1,(H−26−29−120)/450)이다. 작은 양수에서 가독성이 무너지거나 잔여 높이가 0 이하면 읽을 수 있는 크기와 세로 스크롤을 제공한다. 폭도 함께 제한하고 비율 250:450을 보존한다. 펼친 Fold에서는 기존 최대 600dp 콘텐츠 열을 가운데 두고 배경만 창을 채운다. 분리 힌지가 있으면 연속된 한 영역 안에서 무대·선택 줄·CTA를 계산한다. 루트 인셋 중복 적용을 피한다.
4. 후속 검수는 커버 화면, 펼친 내부 화면, 가로·분할 창에서 선택 줄 끝 항목과 CTA에 도달하는지 확인한다. 카드 선택 직후 접고 펼쳐도 선택·저장 횟수가 유지되고 다음 교체의 출발점이 새 슬롯 중심인지 확인한다. 큰 글꼴·TalkBack·애니메이션 배율 0·제스처/3버튼 내비게이션을 포함한다. 저장 연타 시 POST 1회, 재탭·무변경 완료 시 0회, 실패 후 재시도와 이전 단계 복원을 각각 확인한다.

원본 대조 위치는 iOS Presentation/Sources/Features/MyProfile 아래 MyStyleSettingView.swift, MyStyleSettingFeature.swift, MyProfileFeature.swift와 MyStyleSetting/Components의 VelvetCardStage.swift, VelvetCard.swift, EmptySelectionCard.swift, SmallStyleCard.swift, NoneStyleCard.swift다. 앞의 View와 Feature도 MyStyleSetting 하위에 있다. Android 네트워크 대조 대상은 core/data의 CommunityService, CommunityRepositoryImpl, UpdateCommunityProfileRequest, ProfileUpdateJsonAdapterFactory다.
