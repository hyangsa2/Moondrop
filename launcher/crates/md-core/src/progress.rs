use std::sync::Arc;

/// 설치/실행 단계. UI가 사용자 언어로 표시한다.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Stage {
    ResolveVersion,
    DownloadGame,
    ExtractNatives,
    PrepareJava,
    Launch,
}

#[derive(Debug, Clone)]
pub enum Event {
    Stage(Stage),
    DownloadStarted {
        files: usize,
        bytes: u64,
    },
    DownloadProgress {
        done_files: usize,
        total_files: usize,
        done_bytes: u64,
        total_bytes: u64,
    },
    Warning(String),
}

/// 진행 상황 수신자. 어느 스레드에서든 호출될 수 있으므로 가볍게 처리해야 한다.
#[derive(Clone)]
pub struct Reporter(Arc<dyn Fn(Event) + Send + Sync>);

impl Reporter {
    pub fn new(f: impl Fn(Event) + Send + Sync + 'static) -> Self {
        Self(Arc::new(f))
    }

    pub fn silent() -> Self {
        Self::new(|_| {})
    }

    pub fn emit(&self, event: Event) {
        (self.0)(event)
    }

    pub fn stage(&self, stage: Stage) {
        self.emit(Event::Stage(stage))
    }
}
