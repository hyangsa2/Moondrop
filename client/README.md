# client

Tide 로더와 Moondrop 클라이언트. Java 8 바이트코드 대상 (빌드는 JDK 21).

## 모듈

| 모듈 | 상태 | 역할 |
|---|---|---|
| `tide-bootstrap/` | ✅ 동작 | 진입점, 색인 클래스로더, 변환기 파이프라인, Mojang 매핑 리매퍼, Mixin 서비스 |
| `moondrop/` | ✅ 동작 | 실제 기능. 지금은 창 제목 + FPS/하위 1% HUD |
| `tide-api/` | 예정 | 이벤트, 모듈, 설정 스키마, 렌더 API (버전 무관) |
| `tide-ipc/` | 예정 | 런처와 통신 |

## 빌드와 실행

```powershell
cd client
.\gradlew.bat build
cd ..\launcher
cargo run --release -p md-cli -- launch 1.16.1 --offline Steve `
  --tide ..\client\tide-bootstrap\build\libs\tide-bootstrap.jar `
  --mod ..\client\moondrop\build\libs\moondrop.jar
```

첫 빌드는 Mojang에서 1.16.1 jar와 공식 매핑을 받아(SHA1 검증) `client/.cache/` 에 공식 이름 jar를 만든다.
이 폴더는 git에 올리지 않는다 (마인크래프트 재배포 금지).

## 동작 방식

### 이름: 실행 중인 게임 자체를 공식 이름으로

1. 런처가 Mojang 공식 매핑(`client_mappings`)을 함께 받아 `-Dtide.mappings` 로 넘긴다.
2. Tide가 원본 jar를 공식 이름 jar로 바꾼다. 처음 한 번만 약 4.5초 걸리고, 이후에는 해시 확인만 해서 0.1초다.
   - 캐시 키 = 원본 jar 해시 + 매핑 해시 + 리매퍼 버전
3. 게임이 실제로 `net.minecraft.client.Minecraft` 같은 이름으로 돈다.
   - 그래서 Mixin에 refmap이 필요 없고, 크래시 로그도 읽을 수 있다.
4. 개발(Gradle)과 실행(Tide)이 같은 `JarRemapper` 코드를 써서 이름이 항상 일치한다.

리매퍼는 상속 구조를 따라 멤버를 찾고, 람다(invokedynamic)의 인터페이스 메서드 이름까지 바꾼다.
난독화 이름은 디스크립터로 구분한다. 예를 들어 `Gui` 에는 `a` 라는 이름의 메서드가 여럿 있다.

### Mixin

- `TideMixinService` 가 Mixin 0.8.5를 Tide 클래스로더에 연결한다.
- 모드는 jar 안의 `tide.mod.json` 으로 Mixin 설정을 선언한다.
- Mixin 실패는 치명적(critical)으로 처리한다. 필수 패치가 몰래 빠진 채로 실행되지 않고, 어떤 클래스에서 실패했는지 보여주며 멈춘다.

### Moondrop 기능 (현재)

| 기능 | 설명 | 끄기 (바닐라와 비교용) |
|---|---|---|
| 데스크톱 (창 관리자) | 타이틀 화면 = 데스크톱. 싱글/멀티/설정/터미널이 각각 창으로 열림(동시에 여러 개). 제목 표시줄 끌기 이동, 모서리 끌기 크기 조절, 최소화/최대화/닫기, 더블클릭 최대화, 작업 표시줄(앱 실행·전환, 시계, fps). 창 안의 화면 전환은 그 창 안에서, 월드 입장·서버 접속만 전체 화면 | `config/moondrop.properties` 의 `terminalTitle=false` |
| 부팅 화면 | 모장 로딩 화면 대신 OS 부팅 로그: 게임 로그 전체, 리소스 리로드 단계별 시작/완료와 소요 시간, CPU/GPU/GL 정보, 진행 막대 | `bootScreen=false` |
| 설정 화면 | 바닐라 옵션(버튼 격자 → 하위 창) 대신 카테고리 사이드바 + 한 줄 목록. video/audio/controls/chat/skin/accessibility/language/packs/moondrop. Moondrop 기능 켜고 끄기 포함 | `settingsScreen=false` |
| (이전) 터미널 타이틀 화면 | 밤하늘(별·초승달·빛방울) 위 터미널 창. 부팅 로그, 메뉴, 명령줄 (`sp`, `mp`, `opt`, `quit`, `connect <주소>`, `help`, `clear`, Tab 자동완성). JetBrains Mono 글꼴(GUI 배율로 과샘플링해 선명). 화면 크기에 맞춰 배치 | `-Dmoondrop.vanillaTitle=true` |
| 메뉴 테마 | 모든 메뉴의 흙 배경 → 밤하늘, 버튼/슬라이더 → 평면 스타일, 목록(월드/서버/리소스팩) 배경 → 테마 색 | `-Dmoondrop.vanillaTheme=true` |
| 정밀 프레임 페이서 | 마감 시각 기반(오차 누적 없음) + OS 대기/스핀 하이브리드 + Windows 1ms 타이머 | `-Dmoondrop.pacer=vanilla` |
| 인벤토리 즉시 열기 | 틱(50ms) 대기 없이 다음 프레임에 열기. 서버 관리 인벤토리(말 등)는 바닐라대로 | `-Dmoondrop.vanillaInventory=true` |
| 프레임 통계 HUD | fps, 1%/0.1% low, 프레임 간격 표준편차 | - |
| 측정 로그 | `-Dmoondrop.statsLog=true` (5초마다), `-Dmoondrop.statsWarmupSec=N` (로딩 구간 제외), 인벤토리 열림 지연 자동 기록 | - |

글꼴: JetBrains Mono (SIL Open Font License 1.1). 라이선스 전문은 `moondrop/src/main/resources/assets/moondrop/font/JetBrainsMono-OFL.txt`.

런처에서 JVM 인자 전달: `md launch ... --jvm-arg=-Dmoondrop.pacer=vanilla`

### 클래스로더

- 시작할 때 jar를 한 번만 열어 약 2.7만 클래스의 해시 색인을 만든다. 클래스 조회는 O(1)이다.
- Tide, ASM, Mixin 런타임은 앱 클래스로더에 한 벌만 둔다. 게임과 모드는 Tide 로더가 연다.
