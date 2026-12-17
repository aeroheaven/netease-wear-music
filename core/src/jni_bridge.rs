//! Android JNI 入口。
//!
//! 只暴露一个 `nativeCall(method, argsJson): String`，返回
//! `{"ok":true,"data":...}` 或 `{"ok":false,"error":"..."}`。
//! 单一入口的好处是新增接口不需要改 Kotlin 侧的 `external` 声明，
//! 也不会因为签名不一致导致 `UnsatisfiedLinkError`。

use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Mutex, OnceLock};

use jni::objects::{JObject, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use serde_json::{json, Map, Value};

use crate::api::{download_progress, download_to, NcmClient, Quality};

static CLIENT: OnceLock<Mutex<NcmClient>> = OnceLock::new();

fn client() -> &'static Mutex<NcmClient> {
    CLIENT.get_or_init(|| Mutex::new(NcmClient::new()))
}

fn ok(value: Value) -> String {
    json!({ "ok": true, "data": value }).to_string()
}

fn err(message: impl Into<String>) -> String {
    json!({ "ok": false, "error": message.into() }).to_string()
}

fn dispatch(method: &str, args: &Value) -> String {
    // 下载必须在拿全局锁之前处理：一次 APK 下载要几十秒，
    // 若持锁，期间切歌取播放地址、拉封面会一起被卡住（表现为播放中断）。
    if method == "downloadTo" {
        let url = args.get("url").and_then(Value::as_str).unwrap_or_default();
        let path = args.get("path").and_then(Value::as_str).unwrap_or_default();
        return match download_to(url, path) {
            Ok((bytes, parts)) => ok(json!({ "bytes": bytes, "parts": parts })),
            Err(e) => err(e.to_string()),
        };
    }
    // 进度同样是原子读，不需要拿全局锁
    if method == "downloadProgress" {
        return ok(json!({ "done": download_progress() }));
    }

    let result = catch_unwind(AssertUnwindSafe(|| -> anyhow::Result<Value> {
        let guard = client();
        let mut client = guard.lock().map_err(|e| anyhow::anyhow!("锁被污染: {e}"))?;
        let args = args.as_object().cloned().unwrap_or_else(Map::new);

        let s = |key: &str| -> String {
            args.get(key)
                .and_then(Value::as_str)
                .unwrap_or_default()
                .to_string()
        };
        let ids = |key: &str| -> Vec<String> {
            args.get(key)
                .and_then(Value::as_array)
                .map(|arr| {
                    arr.iter()
                        .filter_map(|v| match v {
                            Value::String(s) => Some(s.clone()),
                            Value::Number(n) => Some(n.to_string()),
                            _ => None,
                        })
                        .collect()
                })
                .unwrap_or_default()
        };
        let num = |key: &str, default: u32| -> u32 {
            args.get(key)
                .and_then(Value::as_u64)
                .map(|v| v as u32)
                .unwrap_or(default)
        };

        Ok(match method {
            "ping" => json!({ "pong": true, "version": env!("CARGO_PKG_VERSION") }),
            "init" => {
                let cookie = s("cookie");
                if !cookie.is_empty() {
                    client.import_cookie(&cookie);
                }
                json!({ "loggedIn": client.is_logged_in() })
            }
            "setCookie" => {
                client.import_cookie(&s("cookie"));
                json!({ "loggedIn": client.is_logged_in() })
            }
            "getCookie" => json!({ "cookie": client.export_cookie() }),
            "fetchBytes" => {
                use base64::Engine;
                let bytes = client.fetch_bytes(&s("url"))?;
                json!({
                    "b64": base64::engine::general_purpose::STANDARD.encode(&bytes),
                    "len": bytes.len(),
                })
            }
            "playerHeaders" => json!({
                "userAgent": client.player_user_agent(),
                "headers": client.player_headers(),
            }),
            "isLoggedIn" => json!({ "loggedIn": client.is_logged_in() }),
            "logout" => client.logout()?,
            "login" => {
                let country = {
                    let c = s("countryCode");
                    if c.is_empty() {
                        "86".to_string()
                    } else {
                        c
                    }
                };
                let phone = s("phone");
                if phone.is_empty() {
                    client.login_email(&s("email"), &s("password"))?
                } else {
                    client.login_cellphone(&phone, &s("password"), &country)?
                }
            }
            "sendCaptcha" => {
                let country = {
                    let c = s("countryCode");
                    if c.is_empty() {
                        "86".to_string()
                    } else {
                        c
                    }
                };
                client.send_captcha(&s("phone"), &country)?
            }
            "loginCaptcha" => {
                let country = {
                    let c = s("countryCode");
                    if c.is_empty() {
                        "86".to_string()
                    } else {
                        c
                    }
                };
                client.login_captcha(&s("phone"), &s("captcha"), &country)?
            }
            "account" => client.account()?,
            "qrCreate" => client.qr_create()?,
            "qrCheck" => client.qr_check(&s("key"))?,
            "comments" => client.comments(&s("id"), num("offset", 0), num("limit", 30))?,
            "commentLike" => client.comment_like(
                &s("id"),
                &s("commentId"),
                args.get("like").and_then(Value::as_bool).unwrap_or(true),
            )?,
            "commentAdd" => client.comment_add(&s("id"), &s("content"))?,
            "commentReply" => client.comment_reply(&s("id"), &s("commentId"), &s("content"))?,
            "commentDelete" => client.comment_delete(&s("id"), &s("commentId"))?,
            "commentFloor" => client.comment_floor(
                &s("id"),
                &s("parentId"),
                args.get("time").and_then(Value::as_i64).unwrap_or(-1),
                num("limit", 20),
            )?,
            "userPlaylists" => client.user_playlists(&s("uid"))?,
            "playlistDetail" => client.playlist_detail(&s("id"))?,
            "songUrl" => {
                let quality = Quality::from_str(&s("quality"));
                client.song_url(&ids("ids"), quality)?
            }
            "songDetail" => client.song_detail(&ids("ids"))?,
            "lyric" => client.lyric(&s("id"))?,
            "search" => client.search(&s("keyword"), num("offset", 0), num("limit", 50))?,
            "searchHot" => client.search_hot()?,
            "userCloud" => client.user_cloud(num("limit", 100), num("offset", 0))?,
            "artistSongs" => client.artist_songs(&s("id"))?,
            "album" => client.album(&s("id"))?,
            "searchType" => client.search_type(
                &s("keyword"),
                num("type", 1),
                num("offset", 0),
                num("limit", 30),
            )?,
            "heartMode" => client.heart_mode(
                &s("id"),
                &s("playlistId"),
                num("count", 20),
            )?,
            "recommendSongs" => client.recommend_songs()?,
            "recommendPlaylists" => client.recommend_playlists()?,
            "likedSongs" => client.liked_songs(&s("uid"))?,
            "like" => client.like(&s("id"), args.get("like").and_then(Value::as_bool).unwrap_or(true))?,
            "scrobble" => client.scrobble(
                &s("id"),
                &s("sourceId"),
                args.get("time").and_then(Value::as_u64).unwrap_or(0),
            )?,
            other => return Err(anyhow::anyhow!("未知方法: {other}")),
        })
    }));

    match result {
        Ok(Ok(value)) => ok(value),
        Ok(Err(e)) => err(format!("{e:#}")),
        Err(_) => err("Rust 侧发生 panic"),
    }
}

fn to_java(env: &mut JNIEnv<'_>, text: String) -> jstring {
    match env.new_string(text) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

/// `NcmBridge.nativeCall(method: String, argsJson: String): String`
#[no_mangle]
pub extern "system" fn Java_com_aeroheaven_neteasewear_data_NcmBridge_nativeCall(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    method: JString<'_>,
    args: JString<'_>,
) -> jstring {
    let method: String = match env.get_string(&method) {
        Ok(s) => s.into(),
        Err(_) => return to_java(&mut env, err("method 参数非法")),
    };
    let args: String = match env.get_string(&args) {
        Ok(s) => s.into(),
        Err(_) => return to_java(&mut env, err("args 参数非法")),
    };
    let parsed: Value = serde_json::from_str(&args).unwrap_or_else(|_| json!({}));
    let response = dispatch(&method, &parsed);
    to_java(&mut env, response)
}
