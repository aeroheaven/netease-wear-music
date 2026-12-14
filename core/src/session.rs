//! 极简 cookie 容器，避免引入额外依赖，同时便于持久化到 Android 侧。

use std::collections::BTreeMap;

/// 需要在会话间保留的字段
const PERSISTED: [&str; 6] = [
    "MUSIC_U",
    "MUSIC_A",
    "__csrf",
    "NMTID",
    "__remember_me",
    // 登录后服务端会下发数字 uid，很多接口（如 /weapi/user/playlist）必须用它
    "userId",
];

#[derive(Debug, Default, Clone)]
pub struct CookieStore {
    map: BTreeMap<String, String>,
}

impl CookieStore {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn get(&self, name: &str) -> Option<&str> {
        self.map.get(name).map(String::as_str)
    }

    pub fn set(&mut self, name: &str, value: &str) {
        let name = name.trim();
        let value = value.trim().trim_matches('"');
        if name.is_empty() {
            return;
        }
        if value.is_empty() {
            self.map.remove(name);
        } else {
            self.map.insert(name.to_string(), value.to_string());
        }
    }

    pub fn clear(&mut self) {
        self.map.clear();
    }

    pub fn has_login(&self) -> bool {
        self.map
            .get("MUSIC_U")
            .map(|v| !v.is_empty())
            .unwrap_or(false)
    }

    /// 吸收一条 `Set-Cookie` 响应头
    pub fn absorb_set_cookie(&mut self, raw: &str) {
        let Some(head) = raw.split(';').next() else {
            return;
        };
        if let Some((name, value)) = head.split_once('=') {
            self.set(name, value);
        }
    }

    /// 还原成 `name=value; name2=value2` 形式
    pub fn to_cookie_string(&self) -> String {
        self.map
            .iter()
            .map(|(k, v)| format!("{k}={v}"))
            .collect::<Vec<_>>()
            .join("; ")
    }

    /// 仅导出需要持久化的字段
    pub fn export(&self) -> String {
        self.map
            .iter()
            .filter(|(k, _)| PERSISTED.contains(&k.as_str()))
            .map(|(k, v)| format!("{k}={v}"))
            .collect::<Vec<_>>()
            .join("; ")
    }

    pub fn import(&mut self, raw: &str) {
        for part in raw.split(';') {
            if let Some((name, value)) = part.split_once('=') {
                self.set(name, value);
            }
        }
    }

    /// 从 `/weapi/w/nuser/account/get` 的 `profile.userId` 之类结果里回填 uid。
    /// 有些登录方式（扫码、短信）不会在 Set-Cookie 里带 `userId`，
    /// 只用 cookie 兜底会拿不到 uid，进而「看不到收藏」。
    pub fn set_user_id(&mut self, uid: &str) {
        let uid = uid.trim();
        if !uid.is_empty() && uid != "0" && uid != "null" {
            self.set("userId", uid);
        }
    }

    /// 取登录用户的数字 uid。
    ///
    /// 注意不能返回 `MUSIC_U`：那是登录 token，不是 uid，
    /// 拿它去请求 `/weapi/user/playlist` 只会得到空列表。
    pub fn user_id(&self) -> Option<String> {
        self.map
            .get("userId")
            .map(|v| v.trim().to_string())
            .filter(|v| !v.is_empty() && v != "0")
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn absorb_and_export() {
        let mut store = CookieStore::new();
        store.absorb_set_cookie("MUSIC_U=abc123; Path=/; Domain=.music.163.com; Max-Age=1296000");
        store.absorb_set_cookie("__csrf=deadbeef; Path=/; Domain=.music.163.com");
        assert!(store.has_login());
        assert_eq!(store.get("__csrf"), Some("deadbeef"));
        assert_eq!(store.export(), "MUSIC_U=abc123; __csrf=deadbeef");
    }

    #[test]
    fn import_round_trip() {
        let mut store = CookieStore::new();
        store.import("MUSIC_U=xyz; __csrf=1");
        assert_eq!(store.get("MUSIC_U"), Some("xyz"));
        assert_eq!(store.get("__csrf"), Some("1"));
    }
}
