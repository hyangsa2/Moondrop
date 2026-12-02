//! 계정. 지금은 오프라인(개발용)만 지원하고, Microsoft 로그인은 L3에서 추가한다.

use anyhow::{bail, Result};
use md5::{Digest, Md5};

#[derive(Debug, Clone)]
pub struct Account {
    pub name: String,
    /// 하이픈 없는 32자리 UUID
    pub uuid: String,
    pub access_token: String,
    /// "legacy"(오프라인) 또는 "msa"
    pub user_type: String,
}

impl Account {
    /// 오프라인 계정. 싱글플레이와 online-mode=false 서버에서만 접속된다.
    pub fn offline(name: &str) -> Result<Self> {
        let valid = (3..=16).contains(&name.len())
            && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_');
        if !valid {
            bail!("닉네임은 영문/숫자/_ 로 3~16자여야 합니다: {name}");
        }
        Ok(Self {
            name: name.to_string(),
            uuid: offline_uuid(name),
            access_token: "0".to_string(),
            user_type: "legacy".to_string(),
        })
    }
}

/// 바닐라 서버와 같은 방식(Java의 UUID.nameUUIDFromBytes)으로 오프라인 UUID를 만든다.
pub fn offline_uuid(name: &str) -> String {
    let mut d: [u8; 16] = Md5::digest(format!("OfflinePlayer:{name}").as_bytes()).into();
    d[6] = (d[6] & 0x0f) | 0x30; // 버전 3
    d[8] = (d[8] & 0x3f) | 0x80; // IETF variant
    hex::encode(d)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn offline_uuid_matches_java() {
        // Java: UUID.nameUUIDFromBytes("OfflinePlayer:Notch".getBytes(UTF_8))
        assert_eq!(offline_uuid("Notch"), "b50ad385829d3141a2167e7d7539ba7f");
    }

    #[test]
    fn rejects_bad_names() {
        assert!(Account::offline("ab").is_err());
        assert!(Account::offline("한글닉").is_err());
        assert!(Account::offline("Steve").is_ok());
    }
}
