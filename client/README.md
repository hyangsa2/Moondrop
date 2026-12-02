# client (예정)

Tide 로더와 Moondrop 클라이언트가 들어갈 자리입니다. Java 8 대상.

- `tide-bootstrap/`  진입점, 변환 클래스로더, 변환 캐시
- `tide-transform/`  Mixin + 자체 ASM 패치, 충돌 검사
- `tide-api/`        이벤트, 모듈, 설정 스키마, 렌더 API (버전 무관)
- `adapter-1.16.1/`  1.16.1 전용 후킹
- `moondrop/`        실제 기능 (HUD, PvP, 비주얼)
- `tide-ipc/`        런처와 통신
