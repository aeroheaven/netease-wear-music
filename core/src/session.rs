//! 极简 cookie 容器，避免引入额外依赖，同时便于持久化到 Android 侧。

use std::collections::BTreeMap;

/// 需要在会话间保留的字段
const PERSISTED: [&str; 5] = ["MUSIC_U", "MUSIC_A", "__csrf", "NMTID", "__remember_me"];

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

    pub fn user_id(&self) -> Option<String> {
        // MUSIC_U 形如 "0011A2B3C4D5E6F7...|0" 或纯 token，取出可用的 uid 需要额外请求，
        // 这里只做是否登录的判断。
        self.map.get("MUSIC_U").cloned()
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
