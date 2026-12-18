# app

앱 시작, 루트 NavHost, 탭 수명, 시스템 바와 푸시 진입을 조율한다. 화면 간 이동은 앱에서 연결하고 기능별 화면 상태는 담당 기능에 둔다.

웹에서 벨트 로그인 화면을 열면 앱 루트가 최초 로그인과 같은 edge-to-edge 및 밝은 상태바 아이콘을 적용한다. 웹 서브뷰로 돌아가면 해당 화면의 상태바 배경을 복원한다.

## 설정 문서 경로

`workspace/local.properties`에 웹 origin 기준 상대 경로를 지정한다. 공지사항은 `NOTICES_PATH`, 서비스 이용약관은 `SERVICE_TERMS_PATH`, 개인정보 처리방침은 `PRIVACY_POLICY`, 마케팅 정보 수신 동의는 `MARKETING_POLICY`, 커뮤니티 운영정책은 `COMMUNITY_GUIDELINES_PATH`를 사용한다. 디버그 빌드는 각 키에 대응하는 `DEV_` 값이 있으면 우선 사용한다.

## ViewModel 구현

- [PushNavigationViewModel](../src/main/java/kr/bjj_oss/push/PushNavigationViewModel.kt)
- [SplashViewModel](../src/main/java/kr/bjj_oss/ui/SplashViewModel.kt)

## 관련 문서

- [Project Documentation](index.md)

Android 13 이상에서 홈 최초 진입 시 미요청 상태라면 알림 권한을 한 번 요청한다. 글·댓글 등록 성공과 밸런스 투표 후 알림 권한 안내는 앱 루트가 관리한다. 지연 시간과 재노출 정책은 [FCM 지침](development/fcm.md)을 따른다.

## 로그인 세션 복원

시작 로그인에서 직접 둘러보기를 선택하면 다음 실행부터 인증 인사 없이 게스트 홈을 연다. 푸시 진입과 웹 로그인 닫기는 선택을 변경하지 않는다. 로그인 성공 시 선택을 지우며 세션 만료 시에는 기억한 선택을 적용하지 않는다.

앱 재시작 시 저장된 세션을 갱신하면 곧바로 홈으로 이동한다. 루트의 [StartupProfileViewModel](../src/main/java/kr/bjj_oss/ui/StartupProfileViewModel.kt)이 새 토큰으로 프로필을 조회하며, 계정이 바뀌면 늦게 도착한 결과를 캐시에 쓰지 않는다. 갱신이 일시적으로 실패하면 스플래시에서 재시도하고, 세션 만료가 확정되면 로그인 경로로 이동한다.

버전 조회(최대 3초)와 세션 복원(화면 대기 최대 10초)은 동시에 시작한다. 필수 업데이트, 연결 실패, 권장 업데이트, 목적지 이동 순으로 결정한다. 연결 안내에서 뒤로 가면 태스크를 백그라운드로 보낸다. 버튼을 누르거나 끊겼던 기본 네트워크가 1초 동안 다시 연결되면 버전 캐시를 건너뛰고 두 검사를 다시 시작한다.

## 시작 화면

MainActivity의 시작 창은 BeltSplash와 같은 파란색을 사용한다. Android 12 이상에서는 투명 벡터로 시스템의 기본 아이콘을 대체한다. 로고와 패턴은 Compose가 그리며, 연결 오류와 업데이트 안내를 표시할 수 있도록 시스템 시작 창을 연장하지 않는다. BrandBlue 변경 시 앱의 splash_background도 함께 갱신한다.

## 홈 화면 앱 아이콘

Android Studio에서 일반 Run/Debug 시 공유 설정 [app - MainActivity](../../.run/app-MainActivity.run.xml)를 선택한다. 띠 아이콘으로 전환하면 기본 런처 별칭이 비활성화되므로 이 설정은 MainActivity를 직접 실행한다. 런처 진입 경로는 기기 홈 화면에서 현재 아이콘을 눌러 별도로 확인한다.

런처 별칭은 별도 태스크의 LauncherEntryActivity로 연결한다. 이 진입점은 MainActivity를 앱 태스크에서 열고 즉시 종료한다. Firebase SDK가 표시한 알림을 누르면 이 진입점이 문자열 `type`, `data`, `commentId`, `pushType`을 MainActivity로 전달한다. 앱이 직접 표시한 알림은 MainActivity를 바로 연다.

[LauncherIcon](../src/main/java/kr/bjj_oss/LauncherIcon.kt)은 프로세스가 백그라운드로 이동하고 3초 뒤 MY 프로필을 확인한다. 그 전에 복귀하면 예약을 취소한다. 프로필 미조회 및 세션 만료 시 기존 아이콘을 유지하고, 띠 미설정·로그아웃·탈퇴 시 기본 아이콘을 사용한다. 전환 실패 시 다음 백그라운드 진입에서 다시 확인한다. 별칭 이름은 AndroidManifest.xml과 LauncherIcon에서 일치해야 한다.

앱 교체 시 [LauncherIconUpdateReceiver](../src/main/java/kr/bjj_oss/LauncherIconUpdateReceiver.kt)가 MY_PACKAGE_REPLACED를 수신해 같은 LauncherIcon 인스턴스로 상태를 검사한다. 활성 별칭이 하나면 변경하지 않는다. 기본과 띠 하나가 함께 활성화되면 띠만 남기고, 모두 꺼졌거나 여러 띠가 활성화되면 기본으로 복구한다. 이후 기존 프로필 기반 전환 정책을 따른다. 업데이트 호환성을 위해 기존 별칭 이름과 초기 활성 상태를 유지한다.

검증 시 앱을 한 번 실행한 기기에서 정상·전체 비활성·중복 상태별로 APK를 덮어 설치하고, 앱을 다시 열기 전에 MAIN/LAUNCHER 조회 결과가 예상한 별칭 하나인지 확인한다. 강제 종료 등으로 시스템 방송이 전달되지 않으면 복구가 실행되지 않을 수 있다.

## 백업 복원과 키 유실

Google 백업과 기기 간 전송에서 세션 DataStore를 제외한다. 재설치 후에는 최근 로그인 표시 없이 로그인 화면에서 시작한다.

세션이 사용 중 만료되면 홈에서 로그인 또는 닫기를 선택한다. 시작 시 자동 로그인에서 만료가 확인되면 로그인 화면에서 한 번 토스트로 알린다. 푸시로 열 콘텐츠가 대기 중이면 게스트로 콘텐츠를 열고 만료 알럿을 표시한다.

게스트 MY의 로그인 버튼은 MY 위에 띠 캐릭터가 있는 로그인 창을 연다. 기존 회원은 창이 닫히면 MY에서 내 프로필을 본다. 둘러보기·뒤로 닫기·가입 그만두기는 게스트 MY로 돌아가고, 닉네임 등록까지 마친 신규 회원만 홈으로 이동한다.

웹에서 가입을 그만두면 로그인 창을 닫고 요청한 웹 화면에 취소를 전달한다. MY 설정에서 로그인하면 설정을 닫고 기존 회원은 MY 프로필로, 신규 회원은 홈으로 이동한다. 둘러보기·뒤로·가입 그만두기는 게스트 설정으로 돌아간다.

## MY 커뮤니티 활동 웹의 수명

커뮤니티 활동은 내비게이션 목적지마다 별도의 웹 스택을 유지한다. 공개 프로필이나 대회 기록 입력이 위에 열려도 아래 웹은 차단·기록 저장 이벤트를 수신한다. 뒤로 가면 같은 문서와 스크롤 위치가 다시 보인다. 커뮤니티 활동 목적지를 스택에서 제거하면 해당 웹 스택도 해제한다.
