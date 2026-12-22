# HyMusic

휴대폰에 저장한 음악과 영상을 한 목록에서 섞어 듣고, **영상** 탭에서 YouTube 영상을 찾아볼 수 있는 Android 플레이어입니다.

**[최신 APK 받기](https://github.com/heohyoyeong/hymusic/releases/latest)** · [변경 이력](https://github.com/heohyoyeong/hymusic/releases) · [문제 신고](https://github.com/heohyoyeong/hymusic/issues)

Android 8.0 이상 · 한국어 UI · 패키지 `kr.moonwave.music`

## 설치와 업데이트

- **직접 설치** — [최신 릴리스](https://github.com/heohyoyeong/hymusic/releases/latest)의 **Assets**에서 파일 이름이 `.apk`로 끝나는 설치 파일을 받으세요.
- **[Obtainium](https://github.com/ImranR98/Obtainium)** — **앱 추가**에서 아래 저장소 주소를 등록하면 새 릴리스를 확인할 수 있습니다.

```text
https://github.com/heohyoyeong/hymusic
```

## 내 음악으로 시작하기

앱은 **음악** 탭에서 열립니다. 파일을 어디에 보관할지에 따라 다음 두 방법 중 하나를 선택하세요.

| 원하는 작업 | 선택할 메뉴 | 파일 처리 방식 |
| --- | --- | --- |
| 이미 모아 둔 음악이나 영상을 그대로 듣기 | **저장 위치 변경 → 폴더 직접 선택** | 앱을 열거나 돌아올 때 폴더의 파일을 찾아 목록에 추가합니다. 원본을 복사하지 않습니다. |
| 여러 위치에 있는 파일을 한곳에 모으기 | **+ 파일 가져오기** | 선택한 파일을 현재 저장 위치에 복사합니다. 원본은 그대로 남습니다. |

직접 선택한 폴더는 새 다운로드의 저장 위치로도 쓰입니다. 자동 검색은 그 폴더 바로 아래의 파일만 확인합니다. 하위 폴더에 곡이 있다면 해당 폴더를 직접 선택하세요.

> **앱을 삭제하기 전에**
>
> 앱 기본 폴더에 저장한 파일은 앱을 삭제하면 함께 지워집니다. 앱을 지워도 파일을 보관하려면 처음부터 휴대폰의 별도 폴더를 지정하세요. 재생목록에서 곡을 삭제해도 저장된 파일은 남습니다.

## 음악과 영상

### 음악 탭

- **자동 셔플** — 기본 목록에 곡이 있고 재생 중이거나 일시정지한 곡이 없으면, 앱을 새로 열 때 무작위 곡부터 재생합니다.
- **랜덤 한 곡**은 지금 들을 곡을 하나 고릅니다. **셔플**은 목록 전체의 재생 순서를 섞습니다. 셔플을 끄면 목록 순서대로 재생합니다.
- **영상 보기**를 누르면 재생 중인 로컬 영상의 화면이 표시됩니다. **음악 모드로 전환**을 누르면 소리만 들을 수 있습니다.
- 화면을 꺼도 음악을 들을 수 있고 잠금화면에서 재생을 제어할 수 있습니다.
- **+ 링크 저장**에서 HTTPS 미디어 주소를 입력하면 바로 스트리밍하거나 MP3·M4A·MP4 파일을 저장할 수 있습니다.

### 영상 탭

1. 상단 **영상**을 누르면 음악이 일시정지되고 뮤직비디오 목록이 열립니다.
2. 검색창에 가수나 영상 제목을 입력하고 **검색**을 누릅니다. 결과에서 썸네일을 누르면 앱 안에서 재생됩니다.
3. 저장할 권한이 있는 영상은 하단 **현재 영상 다운로드 · MP4**를 누릅니다. 저장이 끝나면 **음악** 탭의 기본 재생목록에 추가됩니다.

YouTube 앱에서 **공유 → HyMusic → MP4 저장**으로 보낼 수도 있습니다. 다운로드는 최대 720p이며 영상과 음성을 합치는 동안 임시 저장 공간이 필요합니다.

영상 탭에서 재생하는 온라인 영상은 앱이 백그라운드로 이동하면 일시정지됩니다. 저장한 영상은 음악 탭에서 화면을 끄고 들을 수 있습니다.

## 자주 묻는 질문

**영상 홈이 내 YouTube 추천 목록과 다른 이유는 무엇인가요?**

HyMusic은 독립적으로 개발한 비공식 앱입니다. 영상 홈은 ‘인기 음악 뮤직비디오’ 검색 결과로 구성하며, YouTube 계정의 개인화 추천이나 구독 목록을 동기화하지 않습니다.

**검색은 되는데 영상이 재생되지 않아요.**

검색과 영상 재생은 서로 다른 서버에 연결될 수 있습니다. 화면의 **눌러서 다시 시도**를 누르고 다른 공개 영상도 확인해 보세요. 네트워크, VPN, 영상 공개 범위, 지원 형식 또는 서비스 변경에 따라 재생과 저장이 제한될 수 있습니다.

**다운로드가 끝나지 않아요.**

저장 공간과 선택한 폴더의 쓰기 권한을 확인하세요. 문제가 계속되면 [이슈](https://github.com/heohyoyeong/hymusic/issues)에 HyMusic 버전, Android 버전, 문제가 발생한 단계와 오류 문구를 적어 주세요. 화면을 첨부할 때는 계정 정보와 개인 파일 경로를 가려 주세요.

## 개발자용 빌드

<details>
<summary>Windows에서 디버그 APK 만들기와 테스트 실행하기</summary>

JDK 17, Android SDK Platform 34, Build Tools 34.0.0, Gradle 8.9가 필요합니다. `JAVA_HOME`과 `ANDROID_HOME`을 설정하고 `gradle.bat`을 PATH에 추가하세요.

저장소 루트에서 PowerShell로 실행합니다.

```powershell
.\build.ps1
```

빌드 스크립트는 지정된 버전의 [yt-dlp](https://github.com/yt-dlp/yt-dlp)를 내려받아 SHA-256을 검증하고 APK에 포함합니다. 최초 빌드에는 인터넷 연결이 필요합니다.

- 디버그 APK 경로는 `build/outputs/apk/debug/HyMusic-debug.apk`입니다.
- 디버그 빌드와 공식 릴리스의 서명이 달라 서로 덮어쓸 수 없습니다. 테스트에는 별도 기기나 에뮬레이터를 권장합니다.
- `-Release` 옵션은 별도의 서명키와 인증 정보가 준비된 배포 환경에서만 사용합니다.

### 재생 순서와 링크 처리 테스트

```powershell
New-Item -ItemType Directory -Force build/tests | Out-Null
& "$env:JAVA_HOME\bin\javac.exe" -encoding UTF-8 -d build/tests OrderTest.java VideoLinkTest.java src/Order.java src/VideoLink.java
& "$env:JAVA_HOME\bin\java.exe" -cp build/tests kr.moonwave.music.OrderTest
& "$env:JAVA_HOME\bin\java.exe" -cp build/tests kr.moonwave.music.VideoLinkTest
```

이 테스트는 재생 순서와 입력 링크 처리를 확인합니다. 실제 기기에서의 네트워크 연결, 영상 재생 및 파일 저장은 별도 확인이 필요합니다.

</details>
