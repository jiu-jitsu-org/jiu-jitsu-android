# 대회 탭

현재는 의도적인 빈 화면이다. MY의 대회 기록 관리와 별개의 기능이며 서버 호출을 하지 않는다.

```text
src/main/java/kr/bjj_oss/competition/
├── CompetitionRoute.kt                    # app에서 사용하는 공개 진입점
├── navigation/CompetitionDestination.kt    # feature가 소유하는 직렬화 목적지
└── screen/CompetitionScreen.kt             # 내부 표시 전용 빈 View
```

app의 MainTabHost가 화면 수명/선택을 보유하며 도크는 화면 위에 겹쳐 그린다. Screen이 시스템
인셋이나 하단 바를 추가하면 여백이 중복되므로 목록 개발 시 전달받은 예약 높이를 scroll content
padding으로 적용한다. root 스크롤과 맨 위로 명령은 공통 TabRootScroll/토큰 계약으로 연결한다.

실제 API가 정해지면 feature 내부 UiState/ViewModel을 추가하고 core:data repository 계약을
사용한다. 재사용할 업무 조합이 생길 때만 core:domain UseCase를 둔다. 다른 feature 구현이나
DTO/서비스/저장소 구현에 직접 의존하지 않는다. 아직 사용하지 않는 계층/가짜 데이터는 만들지 않는다.

상세 설계·iOS 대응·검증 상태: [Bottom Navigation](../../docs/workstreams/bottom-navigation.md).
