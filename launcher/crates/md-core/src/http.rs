use std::{
    ffi::OsString,
    path::{Path, PathBuf},
    sync::atomic::{AtomicU64, AtomicUsize, Ordering},
    time::Duration,
};

use anyhow::{bail, Context, Result};
use bytes::Bytes;
use futures::{stream, StreamExt, TryStreamExt};
use serde::de::DeserializeOwned;
use sha1::{Digest, Sha1};

use crate::progress::{Event, Reporter};

/// 받을 파일 하나.
#[derive(Debug, Clone)]
pub struct Download {
    pub url: String,
    pub path: PathBuf,
    pub sha1: Option<String>,
    pub size: Option<u64>,
}

/// HTTP 클라이언트와 병렬 다운로더.
#[derive(Clone)]
pub struct Http {
    client: reqwest::Client,
    concurrency: usize,
    verify_existing: bool,
}

impl Http {
    pub fn new() -> Result<Self> {
        let client = reqwest::Client::builder()
            .user_agent(concat!("moondrop-launcher/", env!("CARGO_PKG_VERSION")))
            .connect_timeout(Duration::from_secs(15))
            .timeout(Duration::from_secs(120))
            .build()?;
        Ok(Self {
            client,
            concurrency: 16,
            verify_existing: false,
        })
    }

    /// true면 이미 있는 파일도 SHA1을 다시 계산해 검사한다(느리지만 확실).
    pub fn with_verify(mut self, verify: bool) -> Self {
        self.verify_existing = verify;
        self
    }

    pub async fn get_bytes(&self, url: &str) -> Result<Bytes> {
        let resp = self
            .client
            .get(url)
            .send()
            .await
            .with_context(|| format!("요청 실패: {url}"))?
            .error_for_status()?;
        Ok(resp.bytes().await?)
    }

    pub async fn get_json<T: DeserializeOwned>(&self, url: &str) -> Result<T> {
        let bytes = self.get_bytes(url).await?;
        serde_json::from_slice(&bytes).with_context(|| format!("JSON 해석 실패: {url}"))
    }

    /// 없거나 손상된 파일만 골라 병렬로 받는다.
    pub async fn fetch_all(&self, items: Vec<Download>, report: &Reporter) -> Result<()> {
        let mut pending = Vec::new();
        for d in items {
            if self.needs_download(&d).await? {
                pending.push(d);
            }
        }
        pending.sort_by(|a, b| a.path.cmp(&b.path));
        pending.dedup_by(|a, b| a.path == b.path);

        let total_files = pending.len();
        if total_files == 0 {
            return Ok(());
        }
        let total_bytes: u64 = pending.iter().filter_map(|d| d.size).sum();
        report.emit(Event::DownloadStarted {
            files: total_files,
            bytes: total_bytes,
        });

        let done_files = AtomicUsize::new(0);
        let done_bytes = AtomicU64::new(0);
        let (done_files, done_bytes) = (&done_files, &done_bytes);

        stream::iter(pending)
            .map(|d| async move {
                let n = self.fetch_one(&d).await?;
                let f = done_files.fetch_add(1, Ordering::Relaxed) + 1;
                let b = done_bytes.fetch_add(n, Ordering::Relaxed) + n;
                report.emit(Event::DownloadProgress {
                    done_files: f,
                    total_files,
                    done_bytes: b,
                    total_bytes,
                });
                Ok::<(), anyhow::Error>(())
            })
            .buffer_unordered(self.concurrency)
            .try_collect::<Vec<()>>()
            .await?;
        Ok(())
    }

    async fn needs_download(&self, d: &Download) -> Result<bool> {
        let Ok(meta) = tokio::fs::metadata(&d.path).await else {
            return Ok(true);
        };
        if let Some(size) = d.size {
            if meta.len() != size {
                return Ok(true);
            }
        }
        if self.verify_existing {
            if let Some(expected) = &d.sha1 {
                return Ok(!file_sha1(&d.path).await?.eq_ignore_ascii_case(expected));
            }
        }
        Ok(false)
    }

    async fn fetch_one(&self, d: &Download) -> Result<u64> {
        let mut last_err = None;
        for attempt in 0..3u64 {
            match self.try_fetch(d).await {
                Ok(n) => return Ok(n),
                Err(e) => {
                    last_err = Some(e);
                    tokio::time::sleep(Duration::from_millis(400 * (attempt + 1))).await;
                }
            }
        }
        Err(last_err
            .expect("시도가 최소 한 번은 실행됨")
            .context(format!("다운로드 실패: {}", d.url)))
    }

    async fn try_fetch(&self, d: &Download) -> Result<u64> {
        let bytes = self.get_bytes(&d.url).await?;
        if let Some(expected) = &d.sha1 {
            let actual = hex::encode(Sha1::digest(&bytes));
            if !actual.eq_ignore_ascii_case(expected) {
                bail!("SHA1 불일치: 기대값 {expected}, 실제 {actual}");
            }
        }
        if let Some(parent) = d.path.parent() {
            tokio::fs::create_dir_all(parent).await?;
        }
        // 임시 파일에 쓴 뒤 이름을 바꿔서, 중간에 끊겨도 깨진 파일이 남지 않게 한다.
        let mut tmp = OsString::from(d.path.as_os_str());
        tmp.push(".part");
        let tmp = PathBuf::from(tmp);
        tokio::fs::write(&tmp, &bytes).await?;
        tokio::fs::rename(&tmp, &d.path).await?;
        Ok(bytes.len() as u64)
    }
}

pub async fn file_sha1(path: &Path) -> Result<String> {
    let bytes = tokio::fs::read(path).await?;
    Ok(hex::encode(Sha1::digest(&bytes)))
}
