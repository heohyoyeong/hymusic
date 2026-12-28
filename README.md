# HyMusic 0.23

HyMusic은 로컬 음악 플레이어와 [PipePipe v5.7.1](https://github.com/InfinityLoop1308/PipePipe/releases/tag/v5.7.1) 영상 앱을 하나의 APK에 담은 독립적인 GPLv3 포크입니다. PipePipe 공식 배포판과 별개로 HyMusic에서 서명하고 업데이트합니다.

## 설치와 업데이트

- [GitHub 최신 버전](https://github.com/heohyoyeong/hymusic/releases/latest)에서 HyMusic APK를 설치하거나 Obtainium의 GitHub 항목에 `https://github.com/heohyoyeong/hymusic`을 등록합니다.
- 0.20~0.22에서 앱을 삭제하지 말고 업데이트하세요. 패키지는 `kr.moonwave.music`이고 버전 코드는 23입니다. Android 8.0 이상을 지원합니다.
- 기존 로컬 재생목록, 앱 안의 Music 폴더와 Android가 유지한 폴더 권한을 이어서 씁니다. 앱을 지우면 내부 복사본이 삭제됩니다.

## 사용 방법

1. **음악**에서 음원이나 로컬 영상 파일을 가져옵니다. 첫 실행 시 기본 목록을 무작위로 재생합니다. 개별 선택과 셔플, 백그라운드 재생을 지원합니다.
2. **영상**을 누르면 같은 앱의 PipePipe 화면에서 검색, 재생, 백그라운드 재생과 다운로드를 사용할 수 있습니다. 영상 홈 상단의 **음악**으로 돌아옵니다.
3. **로그인**은 PipePipe의 YouTube 계정 설정을 엽니다. 이전 실험판에서 승인한 Google 목록 조회 권한은 이전되지 않습니다. 로그인을 선택하면 PipePipe가 이 앱 안에서 계정 세션을 관리합니다. 안내문을 확인하고 필요할 때만 로그인하세요.
4. 영상을 선택하고 다운로드를 눌러 사용 가능한 형식과 화질을 고릅니다. MP4 지원은 영상별로 다릅니다. 저장할 권한이 있는 콘텐츠에만 사용하세요.
5. Android 폴더 선택기를 사용하는 기기에서는 영상 저장 위치가 비어 있고 기존 음악 폴더에 읽기와 쓰기 권한이 모두 있으면 해당 폴더로 초기화합니다. 그 밖에는 영상 설정에서 다운로드 위치를 고릅니다. 로컬 목록은 사용자가 선택한 폴더의 바로 아래 파일을 확인합니다.

서비스가 사람 확인이나 지역 제한을 요구하면 요청이 실패할 수 있습니다. 업데이트는 이 저장소의 GitHub Releases와 Obtainium으로 제공됩니다. PipePipe 공식 APK를 HyMusic 위에 설치할 필요가 없습니다.

## 영상 홈 추천

영상 탭의 기본 홈은 HyMusic에서 최근에 검색한 YouTube 검색어를 최대 3개까지 사용합니다. 로그인 없이 사용할 수 있습니다. Google 계정의 구독 목록이나 YouTube 앱에서 검색한 내용은 자동으로 가져오지 않습니다.

- 최근 검색어를 우선하고, 같은 영상은 한 번만 표시합니다. 여러 채널을 먼저 보여 주고, 시청 기록을 켜 두면 최근 시청한 영상 200개까지 추천에서 제외합니다.
- 검색 결과는 최대 10분 동안 메모리에서 재사용합니다. 사용할 결과가 없거나 아래로 당겨 새로고침하면 해당 검색어로 YouTube에 검색을 요청합니다. 추천을 위해 검색 기록을 추가로 저장하지 않습니다.
- **영상 → 메뉴 → 설정 → 기록 및 캐시 → 검색 기록으로 영상 추천**에서 추천만 끌 수 있습니다. 검색 기록을 끄거나 지우면 기본 목록으로 돌아갑니다. 추천할 결과가 없을 때도 기본 목록을 표시합니다.

## 빌드

이 태그는 두 프로젝트의 소스를 함께 제공합니다. JDK 25, Android SDK Platform 37.0 및 Build Tools 36.0.0과 37.0.0을 준비하고 ANDROID_HOME과 JAVA_HOME을 설정하세요. Windows에서는 다음 명령을 사용합니다.

```powershell
Set-Location PipePipeClient
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease --no-configuration-cache
```

Linux에서는 PipePipeClient에서 `./gradlew :app:testDebugUnitTest :app:assembleRelease --no-configuration-cache`를 실행합니다. 결과물은 `app/build/outputs/apk/release/`에 생성됩니다. 개인 서명 키는 포함되지 않습니다. 별도 키로 서명한 빌드는 기존 배포판 위에 설치할 수 없습니다.

## 출처와 수정 이력

2026-12-29에 HyMusic 프로젝트가 변경한 버전입니다.

- 0.23에서 검색 기록을 이용한 영상 홈 추천과 설정을 추가했습니다. 여러 서비스에서 같은 단어를 검색했을 때 각각의 기록이 구분되도록 수정했습니다.
- 0.22에서 후원, 기여 요청, 프로젝트 홍보, 기부자용 프록시와 원본 앱 업데이트 화면을 제거했습니다. 영상 홈 메뉴에 다운로드, 북마크, 구독, 기록, 설정을 배치했습니다. 시청 기록을 끄면 기록 항목도 숨겨집니다.
- 홈의 기본 탭을 한 개로 줄이고 사용자가 선택한 탭은 보존합니다. YouTube와 YouTube Music 검색을 유지합니다. 영상의 다른 기기 전송과 브라우저 바로가기를 정리했습니다.
- 음악 화면의 장식용 파형을 없애고 파일 가져오기, 랜덤 한 곡, 셔플을 한 줄에 배치했습니다. 영상이 선택되면 영상 보기 버튼이 나타납니다.
- 영상 설정에서 앱 정보 및 라이선스를 열면 원저작자 고지와 GPL 전문을 오프라인으로 읽을 수 있습니다. 이전 서비스용 인증서 검사 예외를 제거했습니다.

- [PipePipe](https://github.com/InfinityLoop1308/PipePipe/tree/5be1829b650f66ac86db26e35909de7594c76bed) v5.7.1과 그 저작권 고지를 따릅니다.
- [PipePipeClient](https://github.com/InfinityLoop1308/PipePipeClient/tree/994c63ddd3596e713557ba0db6caec796c705f24)에서 시작 화면, 앱 ID, 이름, 아이콘, 버전, 배포 설정과 업데이트 확인을 변경했습니다. HyMusic의 로컬 플레이어, 파일 가져오기, 화면 전환, 저장 위치 초기화 및 테스트를 추가했습니다.
- [PipePipeExtractor](https://github.com/InfinityLoop1308/PipePipeExtractor/tree/3f0e7424adbfa2656668c7055dcbfe7aa81f1b27)에서 검색 필터의 문자 인코딩 이름을 표준 `UTF-8`로 수정했습니다.
- NewPipe, PipePipe 및 각 종속 라이브러리의 권리와 고지는 각 저작자에게 있습니다. 원본 프로젝트별 README와 LICENSE, 앱 내부 오픈소스 고지를 함께 확인할 수 있습니다. 이 배포판은 [GNU GPL v3](LICENSE)에 따라 제공되며 어떠한 보증도 제공하지 않습니다.
