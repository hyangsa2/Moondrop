use std::path::{Path, PathBuf};

use anyhow::{anyhow, Result};

/// 런처 데이터 저장 위치.
///
/// 라이브러리와 에셋은 버전/인스턴스끼리 공유한다(같은 파일을 두 번 받지 않음).
///
/// ```text
/// <root>/
///   meta/                     캐시된 메타데이터
///   versions/<id>/<id>.json   버전 정보
///   versions/<id>/<id>.jar    클라이언트 jar
///   versions/<id>/natives/    LWJGL 네이티브
///   libraries/                메이븐 경로 구조
///   assets/indexes, objects   에셋
///   assets/log_configs/       log4j 설정
///   runtimes/<component>/     Java 런타임
///   instances/<name>/         게임 디렉터리
/// ```
#[derive(Debug, Clone)]
pub struct Paths {
    root: PathBuf,
}

impl Paths {
    pub fn new(root: impl Into<PathBuf>) -> Self {
        Self { root: root.into() }
    }

    /// `MOONDROP_HOME` 환경 변수, 없으면 `%LOCALAPPDATA%\moondrop`.
    pub fn default_root() -> Result<PathBuf> {
        if let Some(p) = std::env::var_os("MOONDROP_HOME") {
            return Ok(PathBuf::from(p));
        }
        dirs::data_local_dir()
            .map(|d| d.join("moondrop"))
            .ok_or_else(|| anyhow!("로컬 데이터 폴더를 찾을 수 없습니다"))
    }

    pub fn root(&self) -> &Path {
        &self.root
    }

    pub fn meta(&self) -> PathBuf {
        self.root.join("meta")
    }

    pub fn version_dir(&self, id: &str) -> PathBuf {
        self.root.join("versions").join(id)
    }

    pub fn version_json(&self, id: &str) -> PathBuf {
        self.version_dir(id).join(format!("{id}.json"))
    }

    pub fn client_jar(&self, id: &str) -> PathBuf {
        self.version_dir(id).join(format!("{id}.jar"))
    }

    pub fn natives_dir(&self, id: &str) -> PathBuf {
        self.version_dir(id).join("natives")
    }

    pub fn libraries(&self) -> PathBuf {
        self.root.join("libraries")
    }

    pub fn assets(&self) -> PathBuf {
        self.root.join("assets")
    }

    pub fn asset_index(&self, id: &str) -> PathBuf {
        self.assets().join("indexes").join(format!("{id}.json"))
    }

    pub fn asset_object(&self, hash: &str) -> PathBuf {
        self.assets().join("objects").join(&hash[..2]).join(hash)
    }

    pub fn log_config(&self, id: &str) -> PathBuf {
        self.assets().join("log_configs").join(id)
    }

    pub fn runtime_dir(&self, component: &str) -> PathBuf {
        self.root.join("runtimes").join(component)
    }

    /// Tide 캐시 (공식 이름으로 바꾼 게임 jar 등)
    pub fn tide_cache(&self) -> PathBuf {
        self.root.join("cache").join("tide")
    }

    pub fn instance_dir(&self, name: &str) -> PathBuf {
        self.root.join("instances").join(name)
    }
}
