//! 라이브러리/인자 규칙(rules) 평가.

use crate::meta::{Rule, RuleAction};

/// Mojang 형식의 현재 OS 이름.
pub fn current_os() -> &'static str {
    if cfg!(windows) {
        "windows"
    } else if cfg!(target_os = "macos") {
        "osx"
    } else {
        "linux"
    }
}

/// natives classifier 의 `${arch}` 치환값.
pub fn arch_bits() -> &'static str {
    if cfg!(target_pointer_width = "64") {
        "64"
    } else {
        "32"
    }
}

/// 규칙이 없으면 허용. 있으면 마지막으로 일치한 규칙의 action을 따른다(없으면 거부).
///
/// 기능(features) 플래그는 아직 지원하지 않으므로 모두 false로 본다
/// (데모 모드, 사용자 지정 해상도 등).
pub fn allowed(rules: Option<&[Rule]>) -> bool {
    let Some(rules) = rules else { return true };
    if rules.is_empty() {
        return true;
    }
    let mut result = false;
    for rule in rules {
        if matches(rule) {
            result = rule.action == RuleAction::Allow;
        }
    }
    result
}

fn matches(rule: &Rule) -> bool {
    if let Some(os) = &rule.os {
        if let Some(name) = &os.name {
            if name != current_os() {
                return false;
            }
        }
        if let Some(arch) = &os.arch {
            let is_x86 = cfg!(target_arch = "x86");
            if arch == "x86" && !is_x86 {
                return false;
            }
        }
        // os.version(정규식)은 Windows 10 전용 인자에만 쓰이고, Win10/11에서 모두 일치하므로 무시.
    }
    if let Some(features) = &rule.features {
        if features.values().any(|&wanted| wanted) {
            return false;
        }
    }
    true
}
