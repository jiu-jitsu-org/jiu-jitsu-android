# app

앱 시작, 루트 NavHost, 탭 수명, 시스템 바와 푸시 진입을 조율한다. 화면 간 이동은 앱에서 연결하고 기능별 화면 상태는 담당 기능에 둔다.

웹에서 벨트 로그인 화면을 열면 앱 루트가 최초 로그인과 같은 edge-to-edge 및 밝은 상태바 아이콘을 적용한다. 웹 서브뷰로 돌아가면 해당 화면의 상태바 배경을 복원한다.

## 설정 문서 경로

`workspace/local.properties`에 웹 origin 기준 상대 경로를 지정한다. 공지사항은 `NOTICES_PATH`, 서비스 이용약관은 `SERVICE_TERMS_PATH`, 개인정보 처리방침은 `PRIVACY_POLICY`, 마케팅 정보 수신 동의는 `MARKETING_POLICY`, 커뮤니티 이용 규칙은 `COMMUNITY_GUIDELINES_PATH`를 사용한다. 디버그 빌드는 각 키에 대응하는 `DEV_` 값이 있으면 우선 사용한다.

## ViewModel 구현

- [PushNavigationViewModel](../src/main/java/kr/bjj_oss/push/PushNavigationViewModel.kt)
- [SplashViewModel](../src/main/java/kr/bjj_oss/ui/SplashViewModel.kt)

## 관련 문서

- [Project Documentation](index.md)

Android 13 이상에서 홈 최초 진입 시 미요청 상태라면 알림 권한을 한 번 요청한다. 글·댓글 등록 성공과 밸런스 투표 후 알림 권한 안내는 앱 루트가 관리한다. 지연 시간과 재노출 정책은 [FCM 지침](development/fcm.md)을 따른다.

## 로그인 세션 복원

시작 로그인에서 직접 둘러보기를 선택하면 다음 실행부터 인증 인사 없이 게스트 홈을 연다. 푸시 진입과 웹 로그인 닫기는 선택을 변경하지 않는다. 로그인 성공 시 선택을 지우며 세션 만료 시에는 기억한 선택을 적용하지 않는다.

앱 재시작 시 저장된 세션을 갱신하면 곧바로 홈으로 이동한다. 루트의 [StartupProfileViewModel](../src/main/java/kr/bjj_oss/ui/StartupProfileViewModel.kt)이 새 토큰으로 프로필을 조회하며, 계정이 바뀌면 늦게 도착한 결과를 캐시에 쓰지 않는다. 갱신이 일시적으로 실패하면 스플래시에서 재시도하고, 세션 만료가 확정되면 로그인 경로로 이동한다.

## 시작 화면

MainActivity의 시작 창은 BeltSplash와 같은 파란색을 사용한다. Android 12 이상에서는 투명 벡터로 시스템의 기본 아이콘을 대체한다. 로고와 패턴은 Compose가 그리며, 연결 오류와 업데이트 안내를 표시할 수 있도록 시스템 시작 창을 연장하지 않는다. BrandBlue 변경 시 앱의 splash_background도 함께 갱신한다.

## 홈 화면 앱 아이콘

런처 별칭은 별도 태스크의 LauncherEntryActivity로 연결한다. 이 진입점은 MainActivity를 앱 태스크에서 열고 즉시 종료한다. 푸시는 기존처럼 MainActivity로 직접 전달한다.

[LauncherIcon](../src/main/java/kr/bjj_oss/LauncherIcon.kt)은 프로세스가 백그라운드로 이동하고 3초 뒤 MY 프로필을 확인한다. 그 전에 복귀하면 예약을 취소한다. 프로필 미조회 및 세션 만료 시 기존 아이콘을 유지하고, 띠 미설정·로그아웃·탈퇴 시 기본 아이콘을 사용한다. 전환 실패 시 다음 백그라운드 진입에서 다시 확인한다. 별칭 이름은 AndroidManifest.xml과 LauncherIcon에서 일치해야 한다.

## 백업 복원과 키 유실

Google 백업과 기기 간 전송에서 세션 DataStore를 제외한다. 재설치 후에는 최근 로그인 표시 없이 로그인 화면에서 시작한다.
