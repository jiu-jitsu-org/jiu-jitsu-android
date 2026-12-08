# build-logic/convention

앱·라이브러리·기능 모듈에 적용하는 Gradle convention plugin을 관리한다. 여러 모듈에서 공유하는 설정을 여기에 두고 버전은 workspace/gradle/libs.versions.toml에서 관리한다.

각 모듈은 사용하는 문자열만 LocalBuildFields로 선언한다. debug는 DEV_ 접두어를 먼저 조회하고 release는 접두어 없는 키를 사용한다. 기존 공용 키는 debug에서도 사용할 수 있다. BASE_URL과 WEB_ORIGIN은 환경 간 대체를 금지한다. WEB_ORIGIN과 설정 화면 연락처·스토어 주소는 Gradle 속성으로 재정의할 수 있다. Kakao 리디렉션 스킴과 SDK 초기화는 같은 값을 사용한다. BuildConfig와 매니페스트 값은 APK에서 읽을 수 있으므로 서버 전용 비밀은 선언하지 않는다.
