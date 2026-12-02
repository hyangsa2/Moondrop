# Moondrop 개발 메모 (한국어)

PvP 특화 마인크래프트 클라이언트. 첫 대상 버전은 1.16.1.

## 구조

```
moondrop/
├─ launcher/          Rust 런처 (Cargo workspace)
│  └─ crates/
│     ├─ md-core/     UI 없는 핵심 로직: 메타데이터, 설치, Java, 실행
│     └─ md-cli/      개발용 CLI (`md`)
├─ client/            Tide 로더 + Moondrop 클라이언트 (Java 8, 예정)
└─ docs/              설계 문서
```

## 개발용 CLI

```powershell
cd launcher
cargo run --release -p md-cli -- versions
cargo run --release -p md-cli -- install 1.16.1
cargo run --release -p md-cli -- launch 1.16.1 --offline Steve
```

- 게임 파일: `%LOCALAPPDATA%\moondrop` (`--home` 또는 `MOONDROP_HOME` 으로 변경)
- 빌드 출력: `%LOCALAPPDATA%\moondrop-dev\target` (OneDrive 동기화를 피하려고 `launcher/.cargo/config.toml` 에서 지정, git 제외)

마인크래프트 파일은 Mojang 서버에서 사용자 PC로 직접 받으며, 저장소나 배포물에 포함하지 않습니다.
