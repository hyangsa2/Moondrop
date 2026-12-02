//! 바닐라 버전 설치: 메타데이터, 클라이언트 jar, 라이브러리, 네이티브, 에셋, log4j 설정.

use std::{
    collections::HashSet,
    fs::File,
    path::{Path, PathBuf},
};

use anyhow::{anyhow, Context, Result};

use crate::{
    http::{Download, Http},
    meta::{self, Artifact, AssetIndex, VersionJson, VersionManifest},
    paths::Paths,
    progress::{Event, Reporter, Stage},
    rules,
};

/// 실행 준비가 끝난 버전.
#[derive(Debug, Clone)]
pub struct InstalledVersion {
    pub json: VersionJson,
    pub client_jar: PathBuf,
    /// 라이브러리 + 클라이언트 jar (실행 순서대로)
    pub classpath: Vec<PathBuf>,
    pub natives_dir: PathBuf,
    /// log4j 설정 파일 경로가 치환된 JVM 인자
    pub logging_arg: Option<String>,
    /// Mojang 공식 매핑 파일 (있는 버전만)
    pub mappings: Option<PathBuf>,
}

/// 버전 목록. 네트워크가 안 되면 마지막으로 받은 캐시를 쓴다.
pub async fn fetch_manifest(http: &Http, paths: &Paths) -> Result<VersionManifest> {
    let cache = paths.meta().join("version_manifest_v2.json");
    match http.get_bytes(meta::VERSION_MANIFEST_URL).await {
        Ok(bytes) => {
            tokio::fs::create_dir_all(paths.meta()).await?;
            tokio::fs::write(&cache, &bytes).await?;
            Ok(serde_json::from_slice(&bytes)?)
        }
        Err(e) => {
            let bytes = tokio::fs::read(&cache)
                .await
                .map_err(|_| e.context("버전 목록을 받을 수 없고 캐시도 없습니다"))?;
            Ok(serde_json::from_slice(&bytes)?)
        }
    }
}

/// 버전 JSON. 이미 받아둔 게 있으면 네트워크 없이 바로 읽는다.
pub async fn load_version_json(http: &Http, paths: &Paths, id: &str) -> Result<VersionJson> {
    let path = paths.version_json(id);
    if let Ok(bytes) = tokio::fs::read(&path).await {
        if let Ok(json) = serde_json::from_slice(&bytes) {
            return Ok(json);
        }
    }
    let manifest = fetch_manifest(http, paths).await?;
    let entry = manifest
        .versions
        .iter()
        .find(|v| v.id == id)
        .ok_or_else(|| anyhow!("존재하지 않는 버전: {id}"))?;
    http.fetch_all(
        vec![Download {
            url: entry.url.clone(),
            path: path.clone(),
            sha1: Some(entry.sha1.clone()),
            size: None,
        }],
        &Reporter::silent(),
    )
    .await?;
    let bytes = tokio::fs::read(&path).await?;
    serde_json::from_slice(&bytes).with_context(|| format!("버전 정보 해석 실패: {id}"))
}

pub async fn install(
    http: &Http,
    paths: &Paths,
    id: &str,
    report: &Reporter,
) -> Result<InstalledVersion> {
    report.stage(Stage::ResolveVersion);
    let json = load_version_json(http, paths, id).await?;

    let mut downloads = Vec::new();
    let mut classpath = Vec::new();
    let mut natives: Vec<(PathBuf, Vec<String>)> = Vec::new();

    for lib in &json.libraries {
        if !rules::allowed(lib.rules.as_deref()) {
            continue;
        }
        let Some(dl) = &lib.downloads else { continue };

        if let Some(artifact) = &dl.artifact {
            let path = library_path(paths, &lib.name, artifact)?;
            downloads.push(download_of(artifact, path.clone()));
            classpath.push(path);
        }

        let classifier = lib
            .natives
            .as_ref()
            .and_then(|n| n.get(rules::current_os()))
            .map(|c| c.replace("${arch}", rules::arch_bits()));
        if let Some(classifier) = classifier {
            let artifact = dl
                .classifiers
                .as_ref()
                .and_then(|c| c.get(&classifier))
                .ok_or_else(|| anyhow!("{} 에 {classifier} 네이티브가 없습니다", lib.name))?;
            let path = library_path(paths, &format!("{}:{classifier}", lib.name), artifact)?;
            downloads.push(download_of(artifact, path.clone()));
            let exclude = lib.extract.clone().unwrap_or_default().exclude;
            natives.push((path, exclude));
        }
    }

    let client_jar = paths.client_jar(id);
    downloads.push(download_of(&json.downloads.client, client_jar.clone()));
    classpath.push(client_jar.clone());
    dedupe(&mut classpath);

    let mappings = json.downloads.client_mappings.as_ref().map(|a| {
        let path = paths.version_dir(id).join(format!("{id}-client-mappings.txt"));
        downloads.push(download_of(a, path.clone()));
        path
    });

    // log4j 설정 (Log4Shell 패치)
    let mut logging_arg = None;
    if let Some(entry) = json.logging.as_ref().and_then(|l| l.client.as_ref()) {
        let path = paths.log_config(&entry.file.id);
        downloads.push(Download {
            url: entry.file.url.clone(),
            path: path.clone(),
            sha1: Some(entry.file.sha1.clone()),
            size: Some(entry.file.size),
        });
        logging_arg = Some(
            entry
                .argument
                .replace("${path}", &path.to_string_lossy()),
        );
    }

    // 에셋 인덱스는 작으니 먼저 받고, 그 안의 객체들을 한 번에 받는다.
    let index_path = paths.asset_index(&json.asset_index.id);
    http.fetch_all(
        vec![Download {
            url: json.asset_index.url.clone(),
            path: index_path.clone(),
            sha1: Some(json.asset_index.sha1.clone()),
            size: Some(json.asset_index.size),
        }],
        &Reporter::silent(),
    )
    .await?;
    let index: AssetIndex = serde_json::from_slice(&tokio::fs::read(&index_path).await?)
        .context("에셋 인덱스 해석 실패")?;
    for obj in index.objects.values() {
        downloads.push(Download {
            url: format!("{}/{}/{}", meta::RESOURCES_URL, &obj.hash[..2], obj.hash),
            path: paths.asset_object(&obj.hash),
            sha1: Some(obj.hash.clone()),
            size: Some(obj.size),
        });
    }

    report.stage(Stage::DownloadGame);
    http.fetch_all(downloads, report).await?;

    report.stage(Stage::ExtractNatives);
    let natives_dir = paths.natives_dir(id);
    {
        let natives_dir = natives_dir.clone();
        tokio::task::spawn_blocking(move || extract_natives(&natives, &natives_dir)).await??;
    }

    if json.logging.is_none() {
        report.emit(Event::Warning(format!(
            "{id} 에 log4j 설정이 없습니다"
        )));
    }

    Ok(InstalledVersion {
        json,
        client_jar,
        classpath,
        natives_dir,
        logging_arg,
        mappings,
    })
}

fn library_path(paths: &Paths, name: &str, artifact: &Artifact) -> Result<PathBuf> {
    let rel = match &artifact.path {
        Some(p) => p.clone(),
        None => meta::maven_path(name).ok_or_else(|| anyhow!("잘못된 라이브러리 이름: {name}"))?,
    };
    Ok(paths.libraries().join(rel))
}

fn download_of(a: &Artifact, path: PathBuf) -> Download {
    Download {
        url: a.url.clone(),
        path,
        sha1: Some(a.sha1.clone()),
        size: Some(a.size),
    }
}

fn dedupe(v: &mut Vec<PathBuf>) {
    let mut seen = HashSet::new();
    v.retain(|p| seen.insert(p.clone()));
}

/// 네이티브 jar들을 압축 해제한다. 같은 구성으로 이미 풀어둔 상태면 건너뛴다
/// (게임 실행 중엔 DLL이 잠겨 있어 덮어쓸 수 없기 때문).
fn extract_natives(jars: &[(PathBuf, Vec<String>)], dir: &Path) -> Result<()> {
    let marker = dir.join(".moondrop-natives");
    let fingerprint = jars
        .iter()
        .map(|(p, _)| p.to_string_lossy().into_owned())
        .collect::<Vec<_>>()
        .join("\n");
    if std::fs::read_to_string(&marker).ok().as_deref() == Some(fingerprint.as_str()) {
        return Ok(());
    }

    if dir.exists() {
        std::fs::remove_dir_all(dir).context("기존 네이티브 폴더 삭제 실패 (게임이 실행 중인가요?)")?;
    }
    std::fs::create_dir_all(dir)?;

    for (jar, exclude) in jars {
        let file = File::open(jar).with_context(|| format!("열기 실패: {}", jar.display()))?;
        let mut zip = zip::ZipArchive::new(file)?;
        for i in 0..zip.len() {
            let mut entry = zip.by_index(i)?;
            if entry.is_dir() || exclude.iter().any(|x| entry.name().starts_with(x.as_str())) {
                continue;
            }
            let Some(rel) = entry.enclosed_name() else { continue };
            let out = dir.join(rel);
            if let Some(parent) = out.parent() {
                std::fs::create_dir_all(parent)?;
            }
            let mut f = File::create(&out)?;
            std::io::copy(&mut entry, &mut f)?;
        }
    }

    std::fs::write(&marker, fingerprint)?;
    Ok(())
}
