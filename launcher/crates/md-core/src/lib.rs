//! Moondrop 런처 핵심 로직. UI와 무관하게 동작하며, CLI와 Tauri 앱이 함께 사용한다.

pub mod account;
pub mod http;
pub mod install;
pub mod java;
pub mod launch;
pub mod meta;
pub mod paths;
pub mod progress;
pub mod rules;

pub use account::Account;
pub use http::Http;
pub use install::InstalledVersion;
pub use launch::LaunchOptions;
pub use paths::Paths;
pub use progress::{Event, Reporter, Stage};

pub const LAUNCHER_NAME: &str = "moondrop";
pub const LAUNCHER_VERSION: &str = env!("CARGO_PKG_VERSION");
