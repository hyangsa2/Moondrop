//! Mojang 배포 Java 런타임 자동 설치. 1.16.1은 `jre-legacy` (Java 8).

use std::{collections::HashMap, path::PathBuf};

use anyhow::{anyhow, bail, Result};
use serde::Deserialize;
use sha1::{Digest, Sha1};

use crate::{
    http::{Download, Http},
    meta::Artifact,
    paths::Paths,
    progress::{Reporter, Stage},
};

pub const RUNTIME_INDEX_URL: &str = "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";
pub const DEFAULT_COMPONENT: &str = "jre-legacy";

#[derive(Debug, Deserialize)]
struct RuntimeEntry {
    manifest: Artifact,
    version: RuntimeVersion,
}

#[derive(Debug, Deserialize)]
struct RuntimeVersion {
    name: String,
}

#[derive(Debug, Deserialize)]
struct RuntimeManifest {
    files: HashMap<String, RuntimeFile>,
}

#[derive(Debug, Deserialize)]
struct RuntimeFile {
    #[serde(rename = "type")]
    kind: String,
    downloads: Option<RuntimeDownloads>,
    #[serde(default)]
    #[cfg_attr(not(unix), allow(dead_code))]
    executable: bool,
}

#[derive(Debug, Deserialize)]
struct RuntimeDownloads {
    raw: Artifact,
}

/// Mojang 런타임 인덱스의 플랫폼 키.
pub fn platform_key() -> Result<&'static str> {
    use std::env::consts::{ARCH, OS};
    Ok(match (OS, ARCH) {
        ("windows", "x86_64") => "windows-x64",
        ("windows", "x86") => "windows-x86",
        ("windows", "aarch64") => "windows-arm64",
        ("macos", "x86_64") => "mac-os",
        ("macos", "aarch64") => "mac-os-arm64",
        ("linux", "x86_64") => "linux",
        ("linux", "x86") => "linux-i386",
        _ => bail!("지원하지 않는 플랫폼: {OS}/{ARCH}"),
    })
}

fn java_exe(dir: &std::path::Path) -> PathBuf {
    if cfg!(windows) {
        dir.join("bin").join("java.exe")
    } else if cfg!(target_os = "macos") {
        dir.join("jre.bundle/Contents/Home/bin/java")
    } else {
        dir.join("bin/java")
    }
}

/// 런타임이 없으면 받고, java 실행 파일 경로를 돌려준다.
pub async fn ensure_runtime(
    http: &Http,
    paths: &Paths,
    component: &str,
    report: &Reporter,
) -> Result<PathBuf> {
    let dir = paths.runtime_dir(component);
    let marker = dir.join(".moondrop-runtime");
    let exe = java_exe(&dir);
    if marker.exists() && exe.exists() {
        return Ok(exe);
    }

    report.stage(Stage::PrepareJava);
    let index: HashMap<String, HashMap<String, Vec<RuntimeEntry>>> =
        http.get_json(RUNTIME_INDEX_URL).await?;
    let platform = platform_key()?;
    let entry = index
        .get(platform)
        .and_then(|p| p.get(component))
        .and_then(|v| v.first())
        .ok_or_else(|| anyhow!("{platform} 용 {component} 런타임이 없습니다"))?;

    let bytes = http.get_bytes(&entry.manifest.url).await?;
    let actual = hex::encode(Sha1::digest(&bytes));
    if !actual.eq_ignore_ascii_case(&entry.manifest.sha1) {
        bail!("런타임 매니페스트 SHA1 불일치");
    }
    let manifest: RuntimeManifest = serde_json::from_slice(&bytes)?;

    let mut downloads = Vec::new();
    for (rel, file) in &manifest.files {
        let path = dir.join(rel);
        match file.kind.as_str() {
            "directory" => tokio::fs::create_dir_all(&path).await?,
            "file" => {
                if let Some(d) = &file.downloads {
                    downloads.push(Download {
                        url: d.raw.url.clone(),
                        path,
                        sha1: Some(d.raw.sha1.clone()),
                        size: Some(d.raw.size),
                    });
                }
            }
            _ => {} // 심볼릭 링크: Windows 런타임에는 없음
        }
    }
    http.fetch_all(downloads, report).await?;

    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        for (rel, file) in &manifest.files {
            if file.kind == "file" && file.executable {
                let p = dir.join(rel);
                std::fs::set_permissions(&p, std::fs::Permissions::from_mode(0o755))?;
            }
        }
    }

    if !exe.exists() {
        bail!("런타임 설치 후 java 실행 파일을 찾을 수 없습니다: {}", exe.display());
    }
    tokio::fs::write(&marker, &entry.version.name).await?;
    Ok(exe)
}
