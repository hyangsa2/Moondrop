//! 실행 명령 조립.

use std::{collections::HashMap, path::PathBuf, process::Command};

use anyhow::Result;

use crate::{
    account::Account,
    install::InstalledVersion,
    meta::Argument,
    paths::Paths,
    rules, LAUNCHER_NAME, LAUNCHER_VERSION,
};

#[derive(Debug, Clone)]
pub struct LaunchOptions {
    pub java: PathBuf,
    pub game_dir: PathBuf,
    pub account: Account,
    pub memory_mb: u32,
    pub extra_jvm_args: Vec<String>,
    /// 클래스패스 맨 앞에 붙는다 (Tide 로더 jar 자리)
    pub extra_classpath: Vec<PathBuf>,
    /// 바닐라 대신 실행할 메인 클래스 (예: `moondrop.tide.Bootstrap`)
    pub main_class: Option<String>,
}

pub fn build_command(
    paths: &Paths,
    v: &InstalledVersion,
    o: &LaunchOptions,
) -> Result<Command> {
    std::fs::create_dir_all(&o.game_dir)?;

    let sep = if cfg!(windows) { ";" } else { ":" };
    let classpath = o
        .extra_classpath
        .iter()
        .chain(v.classpath.iter())
        .map(|p| p.to_string_lossy().into_owned())
        .collect::<Vec<_>>()
        .join(sep);

    let s = |p: &std::path::Path| p.to_string_lossy().into_owned();
    let json = &v.json;
    let vars: HashMap<&str, String> = [
        ("auth_player_name", o.account.name.clone()),
        ("auth_uuid", o.account.uuid.clone()),
        ("auth_access_token", o.account.access_token.clone()),
        ("auth_session", o.account.access_token.clone()),
        ("user_type", o.account.user_type.clone()),
        ("user_properties", "{}".to_string()),
        ("version_name", json.id.clone()),
        ("version_type", json.kind.clone()),
        ("game_directory", s(&o.game_dir)),
        ("assets_root", s(&paths.assets())),
        ("game_assets", s(&paths.assets())),
        ("assets_index_name", json.asset_index.id.clone()),
        ("natives_directory", s(&v.natives_dir)),
        ("library_directory", s(&paths.libraries())),
        ("classpath_separator", sep.to_string()),
        ("classpath", classpath),
        ("launcher_name", LAUNCHER_NAME.to_string()),
        ("launcher_version", LAUNCHER_VERSION.to_string()),
    ]
    .into_iter()
    .collect();

    let mut jvm = vec![
        format!("-Xmx{}M", o.memory_mb),
        format!("-Xms{}M", o.memory_mb.min(512)),
        // Log4Shell 추가 방어 (log4j 2.10+에서만 효과, 그 이하는 아래 설정 파일이 막음)
        "-Dlog4j2.formatMsgNoLookups=true".to_string(),
    ];
    if let Some(arg) = &v.logging_arg {
        jvm.push(arg.clone());
    }
    match &json.arguments {
        Some(args) => jvm.extend(resolve(&args.jvm, &vars)),
        None => {
            for a in ["-Djava.library.path=${natives_directory}", "-cp", "${classpath}"] {
                jvm.push(substitute(a, &vars));
            }
        }
    }
    jvm.extend(o.extra_jvm_args.iter().cloned());

    let game: Vec<String> = match (&json.arguments, &json.minecraft_arguments) {
        (Some(args), _) => resolve(&args.game, &vars),
        (None, Some(legacy)) => legacy
            .split_whitespace()
            .map(|a| substitute(a, &vars))
            .collect(),
        (None, None) => Vec::new(),
    };

    let main_class = o.main_class.as_deref().unwrap_or(&json.main_class);

    let mut cmd = Command::new(&o.java);
    cmd.current_dir(&o.game_dir)
        .args(&jvm)
        .arg(main_class)
        .args(&game);
    Ok(cmd)
}

fn resolve(args: &[Argument], vars: &HashMap<&str, String>) -> Vec<String> {
    let mut out = Vec::new();
    for arg in args {
        match arg {
            Argument::Plain(s) => out.push(substitute(s, vars)),
            Argument::Conditional { rules: r, value } => {
                if rules::allowed(Some(r)) {
                    out.extend(value.as_slice().iter().map(|s| substitute(s, vars)));
                }
            }
        }
    }
    out
}

/// `${key}` 를 값으로 바꾼다. 모르는 키는 그대로 둔다.
fn substitute(input: &str, vars: &HashMap<&str, String>) -> String {
    let mut out = String::with_capacity(input.len());
    let mut rest = input;
    while let Some(start) = rest.find("${") {
        out.push_str(&rest[..start]);
        let after = &rest[start + 2..];
        match after.find('}') {
            Some(end) => {
                let key = &after[..end];
                match vars.get(key) {
                    Some(v) => out.push_str(v),
                    None => out.push_str(&rest[start..start + 2 + end + 1]),
                }
                rest = &after[end + 1..];
            }
            None => {
                out.push_str(&rest[start..]);
                rest = "";
            }
        }
    }
    out.push_str(rest);
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn substitute_works() {
        let vars: HashMap<&str, String> = [("a", "1".to_string())].into_iter().collect();
        assert_eq!(substitute("x${a}y", &vars), "x1y");
        assert_eq!(substitute("${b}", &vars), "${b}");
        assert_eq!(substitute("-Dp=${a}:${a}", &vars), "-Dp=1:1");
        assert_eq!(substitute("broken ${a", &vars), "broken ${a");
    }
}
