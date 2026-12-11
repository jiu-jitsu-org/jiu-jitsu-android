# 앱 아이콘 변경 및 운영 검토

벨트별 홈 화면 아이콘을 유지하는 동안 `activity-alias`와 `PackageManager`를 사용한다. 운영 우선순위는 출시된 별칭의 호환성을 유지하고, 서명된 두 버전 사이의 업데이트와 실제 런처 실행을 검증하는 것이다. 배포 전 검증이 갖춰지면 변경 예약과 상태 저장을 개선할 필요가 있는지 판단한다.

## 관찰된 이슈

띠 아이콘이 적용된 기기에서는 `kr.bjj_oss.launcher.Default`가 비활성화되고 해당 띠의 별칭이 활성화된다. 덮어 설치 후에도 이 컴포넌트 상태가 유지되는 것을 에뮬레이터에서 확인했다. 이 상태에서 Android Studio의 기본 `app` 실행 설정이 `Default`를 열려고 하면 다음 오류가 발생한다.

```text
Activity class {kr.bjj_oss/kr.bjj_oss.launcher.Default} does not exist
```

오류가 발생하는 단계는 설치 뒤 Activity 실행이다. 일반 Run/Debug에서는 **app - MainActivity**로 실제 화면을 직접 연다. 홈 화면에서는 활성 별칭이 `LauncherEntryActivity`를 거쳐 `MainActivity`를 연다. IDE 실행과 홈 화면 실행을 모두 확인하는 절차는 [저장소 README](../../../../README.md#android-studio-앱-실행-및-아이콘-테스트)를 참조한다.

Google Play는 IDE 실행 설정과 별개로 앱을 업데이트한다. 배포된 앱을 덮어 업데이트하려면 동일한 앱 ID, 호환되는 서명 인증서, 기존보다 높은 `versionCode`가 필요하다. 설치 후에는 기기가 활성 런처 별칭을 통해 앱을 열 수 있어야 한다. [Google Play 앱 업데이트 조건](https://developer.android.com/google/play/app-updates)

## 현재 구현과 복구 정책

- **별칭과 진입점.** 최초 설치에서는 `Default`만 활성화한다. `White`, `Blue`, `Purple`, `Brown`, `Black`은 기본적으로 비활성화한다. 여섯 별칭 모두 `LauncherEntryActivity`를 공유한다. [매니페스트](../../src/main/AndroidManifest.xml), [Android Activity Alias](https://developer.android.com/guide/topics/manifest/activity-alias-element)
- **일반 전환.** 앱이 백그라운드로 이동하면 3초 후 세션과 프로필을 확인한다. 그 전에 복귀하면 예약을 취소한다. 프로필을 아직 읽지 못했거나 세션이 만료되면 기존 아이콘을 유지하고, 명시적 로그아웃·탈퇴 또는 띠 미설정 시 기본 아이콘을 사용한다. Android 13 이상에서는 변경을 일괄 적용한다. 하위 버전에서는 새 아이콘을 먼저 활성화한다. [LauncherIcon](../../src/main/java/kr/bjj_oss/LauncherIcon.kt), [PackageManager](https://developer.android.com/reference/android/content/pm/PackageManager)
- **앱 교체 후 복구.** `MY_PACKAGE_REPLACED`를 받으면 서버 조회 없이 현재 활성 별칭을 검사한다. 아래 정책으로 런처 진입점을 하나 확보한 뒤, 이후 아이콘 변경은 기존 프로필 정책을 따른다. 강제 종료 상태 등으로 방송을 받지 못하면 해당 복구 경로가 실행되지 않을 수 있다. [LauncherIconUpdateReceiver](../../src/main/java/kr/bjj_oss/LauncherIconUpdateReceiver.kt)

| 업데이트 직후 활성 별칭 | 처리 |
| --- | --- |
| 하나 | 현재 아이콘 유지 |
| 없음 | `Default` 복구 |
| `Default`와 띠 하나 | 해당 띠 유지 |
| 띠 두 개 이상 | `Default` 복구 |

## 운영 리스크와 개선 우선순위

| 우선순위 | 리스크 | 권장 대응 |
| --- | --- | --- |
| 출시 전 | 활성 별칭을 삭제하거나 이름을 바꾸면 업데이트 후 진입점을 잃을 수 있다. 사용자가 중간 버전을 건너뛸 수도 있다. | 출시된 별칭의 전체 이름과 초기 활성 상태를 호환성 기준으로 보존한다. 디자인 변경은 연결된 리소스에서 처리한다. |
| 출시 전 | 코드와 병합된 Release 매니페스트의 별칭 정보가 어긋나면 복구에서도 잘못된 상태를 판단할 수 있다. | 별칭과 초기 활성 상태를 Kotlin enum으로 관리하고, Release 매니페스트에서 출시된 이름, 기본 활성 별칭 1개, 대상 Activity, 런처 인텐트 필터와 아이콘을 CI에서 확인한다. 검사 기준에는 출시된 별칭 목록을 따로 유지한다. |
| 출시 전 | 기기 런처의 캐시 갱신이 늦거나 홈 화면에 배치된 아이콘의 위치가 바뀔 수 있다. | Pixel과 Samsung 실기기에서 홈 화면, 앱 서랍, Play의 **열기**를 확인한다. Android 12 이하와 13 이상에서 각각 전환 경로를 검증한다. |
| 후속 개선 | 백그라운드 진입마다 작업을 예약한다. 3초 대기 중 프로세스가 종료되면 변경 예약이 사라진다. | 벨트 등급 또는 세션 변화가 있을 때만 변경을 예약하도록 개선을 검토한다. 미적용 상태가 자주 유실될 때 계정에 연결된 변경 목표의 로컬 저장을 검토한다. 실제 활성 상태는 계속 `PackageManager`를 기준으로 확인한다. |
| 후속 개선 | 현장에서는 복구나 전환 실패 빈도를 확인하기 어렵다. | 복구 성공 및 실패를 기존 수집 동의 정책에 맞춰 집계하는 방안을 검토한다. |

정확한 3초 지연과 빠른 복귀 시 취소에는 현재 코루틴 방식이 맞다. 실행 시점이 유연한 지속 작업이 필요해질 때 WorkManager 도입을 다시 판단한다. 제품 요구가 앱 안에서 벨트를 보여주는 수준으로 바뀐다면 고정 앱 아이콘으로 런처 상태 관리 비용을 줄일 수 있다.

## 검증 기록과 출시 전 확인

**확인 완료.** Android 16(API 36) 에뮬레이터에서 Debug APK를 데이터 삭제 없이 덮어 설치했다. 앱을 다시 열기 전에 Purple 유지, Default와 Purple 중복 해소, Purple과 Blue 동시 활성 상태의 Default 복구, 활성 별칭이 없는 상태의 Default 복구를 확인했다. 활성 Purple 별칭을 명시적으로 실행해 `MainActivity` 진입도 확인했다. [복구 정책 단위 테스트 4개](../../src/test/java/kr/bjj_oss/LauncherIconRecoveryTest.kt)와 Debug 빌드가 통과했다.

**출시 전 확인할 절차.**

1. Google Play 내부 테스트 트랙에서 첫 버전을 설치한다. 최초 설치에서 기본 아이콘과 앱 실행을 확인한다.
2. 마이페이지에서 띠를 변경하고 앱을 백그라운드로 보낸 뒤 띠 아이콘이 반영되는지 확인한다.
3. 동일 앱의 더 높은 `versionCode`를 배포한 뒤, 앱을 지우지 않고 Play에서 업데이트한다.
4. 로그인 세션과 띠 아이콘이 유지되는지 확인한다. Play의 **열기**, 홈 화면, 앱 서랍에서 앱을 열고, 로그아웃 후 기본 아이콘이 돌아오는지 확인한다.

기존 검증 범위는 로컬 Debug APK와 API 36 에뮬레이터다. 서명된 Play 배포본 사이의 업데이트, Android 12 이하 전환, Samsung 실기기 런처는 추가 검증 대상으로 남아 있다.
