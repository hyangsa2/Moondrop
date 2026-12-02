//! Moondrop 개발용 CLI. 런처 UI 없이 md-core 기능을 바로 시험한다.

use std::{
    path::PathBuf,
    sync::{Arc, Mutex},
    time::Instant,
};

use anyhow::{bail, Result};
use clap::{Parser, Subcommand};
use indicatif::{HumanBytes, ProgressBar, ProgressStyle};
use md_core::{
    install, java, launch, Account, Event, Http, LaunchOptions, Paths, Reporter, Stage,
};

#[derive(Parser)]
#[command(name = "md", version, about = "Moondrop 런처 개발용 CLI")]
struct Cli {
    /// 데이터 폴더 (기본: %LOCALAPPDATA%\moondrop)
    #[arg(long, global = true)]
    home: Option<PathBuf>,

    /// 이미 받은 파일도 SHA1로 다시 검사
    #[arg(long, global = true)]
    verify: bool,

    #[command(subcommand)]
    cmd: Cmd,
}

#[derive(Subcommand)]
enum Cmd {
    /// 버전 목록 보기
    Versions {
        /// 스냅샷 등 전부 표시
        #[arg(long)]
        all: bool,
    },
    /// 버전 설치(다운로드)만 하기
    Install { version: String },
    /// 설치 후 실행
    Launch {
        version: String,
        /// 오프라인 닉네임 (Microsoft 로그인은 추후 지원)
        #[arg(long)]
        offline: String,
        /// 최대 메모리(MB)
        #[arg(long, default_value_t = 2048)]
        memory: u32,
        /// 인스턴스 이름 (게임 폴더)
        #[arg(long, default_value = "default")]
        instance: String,
        /// 실행하지 않고 명령만 출력
        #[arg(long)]
        dry_run: bool,
    },
}

#[tokio::main]
async fn main() -> Result<()> {
    let cli = Cli::parse();
    let root = match cli.home {
        Some(h) => h,
        None => Paths::default_root()?,
    };
    let paths = Paths::new(root);
    let http = Http::new()?.with_verify(cli.verify);
    let report = cli_reporter();

    match cli.cmd {
        Cmd::Versions { all } => {
            let m = install::fetch_manifest(&http, &paths).await?;
            println!("최신 릴리스: {}  /  최신 스냅샷: {}", m.latest.release, m.latest.snapshot);
            for v in m.versions.iter().filter(|v| all || v.kind == "release").take(if all { usize::MAX } else { 30 }) {
                println!("  {:<24} {}", v.id, v.kind);
            }
        }
        Cmd::Install { version } => {
            let t = Instant::now();
            install::install(&http, &paths, &version, &report).await?;
            println!("✔ {version} 설치 완료 ({:.1}초)", t.elapsed().as_secs_f32());
        }
        Cmd::Launch { version, offline, memory, instance, dry_run } => {
            let t = Instant::now();
            let account = Account::offline(&offline)?;
            let installed = install::install(&http, &paths, &version, &report).await?;
            let component = installed
                .json
                .java_version
                .as_ref()
                .map(|j| j.component.clone())
                .unwrap_or_else(|| java::DEFAULT_COMPONENT.to_string());
            let java_exe = java::ensure_runtime(&http, &paths, &component, &report).await?;

            let opts = LaunchOptions {
                java: java_exe,
                game_dir: paths.instance_dir(&instance),
                account,
                memory_mb: memory,
                extra_jvm_args: Vec::new(),
                extra_classpath: Vec::new(),
                main_class: None,
            };
            let mut cmd = launch::build_command(&paths, &installed, &opts)?;
            println!("✔ 준비 완료 ({:.1}초)", t.elapsed().as_secs_f32());

            if dry_run {
                println!("{:?}", cmd);
                return Ok(());
            }
            report.stage(Stage::Launch);
            let status = cmd.status()?;
            if !status.success() {
                bail!("게임이 비정상 종료됨: {status}");
            }
            println!("게임 종료");
        }
    }
    Ok(())
}

fn stage_text(s: Stage) -> &'static str {
    match s {
        Stage::ResolveVersion => "버전 정보 확인",
        Stage::DownloadGame => "게임 파일 확인/다운로드",
        Stage::ExtractNatives => "네이티브 라이브러리 준비",
        Stage::PrepareJava => "Java 런타임 다운로드",
        Stage::Launch => "게임 실행",
    }
}

fn cli_reporter() -> Reporter {
    let bar: Arc<Mutex<Option<ProgressBar>>> = Arc::new(Mutex::new(None));
    Reporter::new(move |event| {
        let mut bar = bar.lock().unwrap();
        match event {
            Event::Stage(s) => println!("▶ {}", stage_text(s)),
            Event::Warning(w) => println!("⚠ {w}"),
            Event::DownloadStarted { files, bytes } => {
                let pb = ProgressBar::new(files as u64);
                pb.set_style(
                    ProgressStyle::with_template(
                        "  {spinner} [{bar:30.cyan/blue}] {pos}/{len} 파일  {msg}",
                    )
                    .unwrap()
                    .progress_chars("=> "),
                );
                pb.set_message(format!("0 B / {}", HumanBytes(bytes)));
                *bar = Some(pb);
            }
            Event::DownloadProgress { done_files, total_files, done_bytes, total_bytes } => {
                if let Some(pb) = bar.as_ref() {
                    pb.set_position(done_files as u64);
                    pb.set_message(format!("{} / {}", HumanBytes(done_bytes), HumanBytes(total_bytes)));
                    if done_files == total_files {
                        pb.finish();
                        *bar = None;
                    }
                }
            }
        }
    })
}
