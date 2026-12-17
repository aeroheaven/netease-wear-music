//! 网易云音乐接口封装。
//!
//! 提供手表端最常用的一组接口，全部以 `serde_json::Value` 返回，
//! 具体的字段裁剪在 Kotlin 侧完成，避免 Rust 与 UI 层强耦合。

use std::fs::File;
use std::io::{Read, Seek, SeekFrom, Write};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};

use anyhow::{anyhow, Context, Result};
use reqwest::blocking::Client;
use reqwest::header::{HeaderMap, HeaderName, HeaderValue};
use reqwest::StatusCode;
use serde_json::{json, Map, Value};

use crate::crypto;
use crate::session::CookieStore;

const BASE_URL: &str = "https://music.163.com";
const EAPI_HOST: &str = "https://interface.music.163.com";
const WATCH_HOST: &str = "https://interface3.music.163.com";

const UA_PC: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
const UA_WATCH: &str = "NeteaseMusic/2.9.105.1776866597(29105);Dalvik/2.1.0 (Linux; U; Android 13; Z9 Build/OPM1.171019.026)";
/// 取封面 / 播放直链时用的 UA。部分 CDN 对没有 UA / Referer 的请求直接 403。
const UA_ASSET: &str = "NeteaseMusic/9.0.75(3010750) Android14;Model:Wear;AppType:android";
const WATCH_MCONFIG: &str = r#"{"IuRPVVmc3WWul9fT":{"version":"135168","appver":"2.9.105"}}"#;
const WATCH_SECRET: &str = "music_middleuser_andrwarelogin";

/// 音质
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Quality {
    Standard,
    Higher,
    Exhigh,
    Lossless,
    Hires,
}

impl Quality {
    pub fn from_str(value: &str) -> Self {
        match value {
            "standard" => Quality::Standard,
            "exhigh" => Quality::Exhigh,
            "lossless" => Quality::Lossless,
            "hires" => Quality::Hires,
            _ => Quality::Higher,
        }
    }

    pub fn as_level(&self) -> &'static str {
        match self {
            Quality::Standard => "standard",
            Quality::Higher => "higher",
            Quality::Exhigh => "exhigh",
            Quality::Lossless => "lossless",
            Quality::Hires => "hires",
        }
    }

    fn encode_type(&self) -> &'static str {
        match self {
            Quality::Standard | Quality::Higher | Quality::Exhigh => "aac",
            _ => "flac",
        }
    }
}

/// 下载进度（已写盘字节）。跨 JNI 传回调太啰嗦，Kotlin 侧轮询这个原子值即可。
static DOWNLOAD_DONE: AtomicU64 = AtomicU64::new(0);

/// 分段阈值：太小的文件拆开反而更慢（每段都要重新建连、跑 TLS）
const MIN_PART_BYTES: u64 = 512 * 1024;
/// 并发段数。手表 WiFi 单连接的吞吐通常远低于链路带宽（RTT 大、拥塞窗口爬升慢），
/// 4 段并发实测能快好几倍；再多就只是加剧争抢。
const DOWNLOAD_THREADS: usize = 4;

pub fn download_progress() -> u64 {
    DOWNLOAD_DONE.load(Ordering::Relaxed)
}

struct Probe {
    size: u64,
    ranged: bool,
}

/// 用一次 `Range: bytes=0-0` 同时探明「文件多大」和「能不能分段」。
///
/// 不用 HEAD：GitHub 的下载地址会 302 到签名 CDN，各家 CDN 对 HEAD 的处理不一致。
/// 另外必须显式 `accept-encoding: identity` —— 这个 crate 开了 gzip feature，
/// 让中间层透明解压的话，Content-Length 与 Range 就不再对应同一份字节。
fn probe(client: &Client, url: &str) -> Result<Probe> {
    let resp = client
        .get(url)
        .header("accept-encoding", "identity")
        .header("range", "bytes=0-0")
        .send()
        .with_context(|| format!("探测失败: {url}"))?;
    let status = resp.status();
    if status == StatusCode::PARTIAL_CONTENT {
        let cr = resp
            .headers()
            .get("content-range")
            .and_then(|v| v.to_str().ok())
            .unwrap_or("")
            .to_string();
        // 形如 bytes 0-0/19571078
        let size = cr
            .rsplit('/')
            .next()
            .and_then(|s| s.trim().parse::<u64>().ok())
            .unwrap_or(0);
        return Ok(Probe { size, ranged: size > 1 });
    }
    if !status.is_success() {
        return Err(anyhow!("HTTP {status}"));
    }
    let len = resp
        .headers()
        .get("content-length")
        .and_then(|v| v.to_str().ok())
        .and_then(|s| s.trim().parse::<u64>().ok())
        .unwrap_or(0);
    Ok(Probe { size: len, ranged: false })
}

/// 拉一个字节区间并写进共享文件的对应偏移。
fn fetch_range(
    client: &Client,
    url: &str,
    start: u64,
    end: u64,
    file: &Arc<Mutex<File>>,
    expect: u64,
) -> Result<()> {
    let mut resp = client
        .get(url)
        .header("accept-encoding", "identity")
        .header("range", format!("bytes={start}-{end}"))
        .send()
        .with_context(|| format!("段 {start}-{end} 请求失败"))?;
    if resp.status() != StatusCode::PARTIAL_CONTENT {
        return Err(anyhow!("段 {start}-{end} 返回 {}", resp.status()));
    }
    let mut off = start;
    // blocking Response 没有 chunk()（那是 async 版的），它实现 std::io::Read
    let mut buf = vec![0u8; 64 * 1024];
    loop {
        let n = resp
            .read(&mut buf)
            .with_context(|| format!("段 {start}-{end} 读取失败"))?;
        if n == 0 {
            break;
        }
        {
            let mut f = file.lock().map_err(|_| anyhow!("文件锁被污染"))?;
            f.seek(SeekFrom::Start(off))?;
            f.write_all(&buf[..n])?;
        }
        off += n as u64;
        DOWNLOAD_DONE.fetch_add(n as u64, Ordering::Relaxed);
    }
    if off - start != expect {
        return Err(anyhow!("段 {start}-{end} 只收到 {} 字节", off - start));
    }
    Ok(())
}

/// 单线程流式下载（不支持 Range 时的退路）。
fn download_single(client: &Client, url: &str, path: &str) -> Result<u64> {
    let mut resp = client
        .get(url)
        .header("accept-encoding", "identity")
        .send()
        .with_context(|| format!("请求失败: {url}"))?;
    if !resp.status().is_success() {
        return Err(anyhow!("HTTP {}", resp.status()));
    }
    let file = Arc::new(Mutex::new(
        File::create(path).with_context(|| format!("无法写入 {path}"))?,
    ));
    let mut total = 0u64;
    let mut buf = vec![0u8; 128 * 1024];
    loop {
        let n = resp.read(&mut buf)?;
        if n == 0 {
            break;
        }
        {
            let mut f = file.lock().map_err(|_| anyhow!("文件锁被污染"))?;
            f.write_all(&buf[..n])?;
        }
        total += n as u64;
        DOWNLOAD_DONE.fetch_add(n as u64, Ordering::Relaxed);
    }
    let f = file.lock().map_err(|_| anyhow!("文件锁被污染"))?;
    f.sync_all()?;
    Ok(total)
}

/// 应用内更新的下载，**默认多线程分段**。
///
/// 刻意**不复用全局 `NcmClient`**：JNI 分发全程持有那个 Mutex，一次 19MB 的下载要几十秒，
/// 期间切歌取播放地址、拉封面会全部一起卡住（表现为播放中断）。这里建一个一次性的
/// blocking Client，同样带内置根证书（webpki-roots），但不碰任何全局状态。
///
/// 边收边写盘而不是先进 Vec：手表堆小，19MB 一次性驻留很容易 OOM。
pub fn download_to(url: &str, path: &str) -> Result<(u64, usize)> {
    if !(url.starts_with("http://") || url.starts_with("https://")) {
        return Err(anyhow!("不支持的 URL: {url}"));
    }
    if path.is_empty() {
        return Err(anyhow!("缺少保存路径"));
    }
    let client = Client::builder()
        .user_agent(UA_ASSET)
        // 整体超时给足：慢网络下 19MB 可能跑几分钟
        .timeout(std::time::Duration::from_secs(600))
        .build()
        .map_err(|e| anyhow!("构造下载客户端失败: {e}"))?;

    DOWNLOAD_DONE.store(0, Ordering::Relaxed);

    let probe = probe(&client, url)?;
    let size = probe.size;
    let parts = if probe.ranged && size >= MIN_PART_BYTES * 2 {
        (size / MIN_PART_BYTES) as usize
    } else {
        0
    };

    let mut used_parts = 1usize;
    let got = if parts == 0 {
        download_single(&client, url, path)?
    } else {
        let parts = parts.min(DOWNLOAD_THREADS);
        used_parts = parts;
        let file = File::create(path).with_context(|| format!("无法写入 {path}"))?;
        // 预分配好长度，各线程按偏移并发写，不需要合并临时文件
        file.set_len(size)?;
        let shared = Arc::new(Mutex::new(file));
        let errors: Arc<Mutex<Vec<String>>> = Arc::new(Mutex::new(Vec::new()));
        {
            let mut handle = shared.lock().map_err(|_| anyhow!("文件锁被污染"))?;
            handle.sync_all()?;
        }
        std::thread::scope(|scope| {
            for i in 0..parts {
                let start = size / parts as u64 * i as u64;
                let end = if i + 1 == parts { size - 1 } else { size / parts as u64 * (i + 1) as u64 - 1 };
                let client = client.clone();
                let file = Arc::clone(&shared);
                let errors = Arc::clone(&errors);
                let url = url.to_string();
                scope.spawn(move || {
                    if let Err(e) = fetch_range(&client, &url, start, end, &file, end - start + 1) {
                        if let Ok(mut es) = errors.lock() {
                            es.push(e.to_string());
                        }
                    }
                });
            }
        });
        let pending = errors.lock().map_err(|_| anyhow!("错误列表被污染"))?;
        if !pending.is_empty() {
            let first = pending[0].clone();
            drop(pending);
            let _ = std::fs::remove_file(path);
            return Err(anyhow!("分段下载失败：{first}"));
        }
        let mut handle = shared.lock().map_err(|_| anyhow!("文件锁被污染"))?;
        handle.sync_all()?;
        size
    };

    if got < 200_000 {
        let _ = std::fs::remove_file(path);
        return Err(anyhow!("下载内容只有 {got} 字节，不像安装包"));
    }
    if probe.size > 0 && got != probe.size {
        let _ = std::fs::remove_file(path);
        return Err(anyhow!("长度不符：期望 {}，实得 {got}", probe.size));
    }
    Ok((got, used_parts))
}

pub struct NcmClient {    http: Client,
    pub cookie: CookieStore,
    device_id: String,
}

impl NcmClient {
    pub fn new() -> Self {
        let http = Client::builder()
            .timeout(std::time::Duration::from_secs(25))
            .build()
            .unwrap_or_else(|_| Client::new());
        Self {
            http,
            cookie: CookieStore::new(),
            device_id: format!("{:x}{:x}", rand::random::<u64>(), rand::random::<u64>()),
        }
    }

    // ------------------------------------------------------------------ cookie

    pub fn import_cookie(&mut self, raw: &str) {
        self.cookie.import(raw);
    }

    pub fn export_cookie(&self) -> String {
        self.cookie.export()
    }

    /// 供播放器 / 图片加载使用的 Cookie 头（原始 `k=v; k2=v2` 形式）
    pub fn cookie_header(&self) -> String {
        self.cookie.to_cookie_string()
    }

    /// 抓取二进制资源（封面图等），全部走 Rust：
    ///
    /// * 用内置的 webpki 根证书，不依赖设备系统信任库；
    /// * 不受 Android `usesCleartextTraffic` 策略限制（网易云图片直链是 `http://`）；
    /// * 带上 UA / Referer / Cookie，避免部分 CDN 返回 403。
    pub fn fetch_bytes(&self, url: &str) -> Result<Vec<u8>> {
        if !(url.starts_with("http://") || url.starts_with("https://")) {
            return Err(anyhow!("不支持的 URL: {url}"));
        }
        let cookie = self.cookie_header();
        let mut req = self
            .http
            .get(url)
            .header("User-Agent", UA_ASSET)
            .header("Referer", "https://music.163.com/");
        if !cookie.is_empty() {
            req = req.header("Cookie", cookie);
        }
        let resp = req.send().with_context(|| format!("请求失败: {url}"))?;
        let status = resp.status();
        if !status.is_success() {
            return Err(anyhow!("HTTP {status}"));
        }
        let bytes = resp.bytes()?.to_vec();
        if bytes.is_empty() {
            return Err(anyhow!("响应为空"));
        }
        Ok(bytes)
    }

    /// 播放器需要的请求头，Kotlin 侧拿去喂 `DefaultHttpDataSource`
    pub fn player_headers(&self) -> Value {
        let mut map = Map::new();
        map.insert("Referer".to_string(), json!("https://music.163.com/"));
        let cookie = self.cookie_header();
        if !cookie.is_empty() {
            map.insert("Cookie".to_string(), json!(cookie));
        }
        Value::Object(map)
    }

    pub fn player_user_agent(&self) -> String {
        UA_ASSET.to_string()
    }

    pub fn is_logged_in(&self) -> bool {
        self.cookie.has_login()
    }

    pub fn logout(&mut self) -> Result<Value> {
        let result = self.weapi("/weapi/logout", Map::new());
        self.cookie.clear();
        result
    }

    fn pc_cookie(&self) -> String {
        let base = format!(
            "os=pc; appver=2.10.6; osver=10; deviceId={}; channel=netease; __remember_me=true",
            self.device_id
        );
        let extra = self.cookie.to_cookie_string();
        if extra.is_empty() {
            base
        } else {
            format!("{base}; {extra}")
        }
    }

    fn watch_cookie(&self) -> String {
        let mut base = format!(
            "osver=13; appver=2.9.105; versioncode=29105; mobilename=Z9; \
             buildver=1776866597; resolution=360x320; brand=XTC; os=andrwear; \
             channel=xtc-store; deviceId={}",
            self.device_id
        );
        for name in ["MUSIC_U", "MUSIC_A", "__csrf"] {
            if let Some(value) = self.cookie.get(name) {
                base.push_str(&format!("; {name}={value}"));
            }
        }
        base
    }

    fn csrf(&self) -> String {
        self.cookie.get("__csrf").unwrap_or_default().to_string()
    }

    // ------------------------------------------------------------------ 传输层

    fn post(&mut self, url: &str, body: String, headers: Vec<(&str, String)>) -> Result<Vec<u8>> {
        let mut map = HeaderMap::new();
        for (name, value) in headers {
            let key = HeaderName::from_bytes(name.as_bytes()).context("header name")?;
            let value = HeaderValue::from_str(&value).context("header value")?;
            map.insert(key, value);
        }
        let response = self
            .http
            .post(url)
            .headers(map)
            .body(body)
            .send()
            .with_context(|| format!("请求失败: {url}"))?;

        let cookies: Vec<String> = response
            .headers()
            .get_all("set-cookie")
            .iter()
            .filter_map(|v| v.to_str().ok())
            .map(str::to_string)
            .collect();
        let status = response.status();
        let bytes = response.bytes().context("读取响应失败")?.to_vec();
        for raw in cookies {
            self.cookie.absorb_set_cookie(&raw);
        }
        if !status.is_success() && bytes.is_empty() {
            return Err(anyhow!("HTTP {}", status.as_u16()));
        }
        Ok(bytes)
    }

    /// weapi 请求
    fn weapi(&mut self, path: &str, params: Map<String, Value>) -> Result<Value> {
        let csrf = self.csrf();
        let url = format!("{BASE_URL}{path}?csrf_token={csrf}");
        let mut params = params;
        params.insert("csrf_token".to_string(), json!(csrf));
        let body = crypto::weapi(&serde_json::to_string(&params)?);
        let cookie = self.pc_cookie();
        let bytes = self.post(
            &url,
            body,
            vec![
                ("Cookie", cookie),
                ("Accept", "*/*".to_string()),
                ("Accept-Language", "zh-CN,zh;q=0.9".to_string()),
                (
                    "Content-Type",
                    "application/x-www-form-urlencoded".to_string(),
                ),
                ("Referer", BASE_URL.to_string()),
                ("User-Agent", UA_PC.to_string()),
            ],
        )?;
        serde_json::from_slice(&bytes).context("响应不是合法 JSON")
    }

    /// eapi 请求（PC 网关，明文响应）
    fn eapi(&mut self, path: &str, params: Map<String, Value>) -> Result<Value> {
        let csrf = self.csrf();
        let api_path = path.replacen("/api", "/eapi", 1);
        let url = format!("{EAPI_HOST}{api_path}");

        let mut header = json!({
            "osver": "16.2",
            "deviceId": "",
            "os": "iPhone OS",
            "appver": "9.0.90",
            "versioncode": "140",
            "mobilename": "",
            "buildver": now_buildver(),
            "resolution": "1920x1080",
            "__csrf": csrf,
            "channel": "",
            "requestId": request_id(),
        });
        if let Some(music_u) = self.cookie.get("MUSIC_U").map(str::to_string) {
            header["MUSIC_U"] = json!(music_u);
        }
        if let Some(music_a) = self.cookie.get("MUSIC_A").map(str::to_string) {
            header["MUSIC_A"] = json!(music_a);
        }

        let mut data = params;
        data.insert("csrf_token".to_string(), json!(csrf));
        data.insert("header".to_string(), header);

        let body = crypto::eapi(path, &serde_json::to_string(&data)?);
        let cookie = self.pc_cookie();
        let bytes = self.post(
            &url,
            body,
            vec![
                ("Cookie", cookie),
                ("Accept", "*/*".to_string()),
                (
                    "Content-Type",
                    "application/x-www-form-urlencoded".to_string(),
                ),
                ("Host", "interface.music.163.com".to_string()),
                ("Referer", BASE_URL.to_string()),
                ("User-Agent", UA_PC.to_string()),
            ],
        )?;
        serde_json::from_slice(&bytes).context("响应不是合法 JSON")
    }

    /// 穿戴端 eapi 请求（手表网关，密文响应）
    fn watch_eapi(&mut self, path: &str, params: Map<String, Value>) -> Result<Value> {
        let api_path = path.replacen("/api", "/eapi", 1);
        let url = format!("{WATCH_HOST}{api_path}");

        let mut header = json!({
            "osver": "13",
            "appver": "2.9.105",
            "versioncode": "29105",
            "mobilename": "Z9",
            "distributeChannel": "andrwear${\"channel\":\"xtc-store\"}",
            "buildver": "1776866597",
            "resolution": "360x320",
            "brand": "XTC",
            "os": "andrwear",
            "channel": "xtc-store",
            "deviceId": self.device_id.clone(),
            "requestId": "",
        });
        for name in ["MUSIC_U", "MUSIC_A", "__csrf"] {
            if let Some(value) = self.cookie.get(name).map(str::to_string) {
                header[name] = json!(value);
            }
        }

        let mut data = params;
        data.insert("header".to_string(), header);
        data.insert("e_r".to_string(), json!("true"));

        let body = crypto::eapi(path, &serde_json::to_string(&data)?);
        let cookie = self.watch_cookie();
        let bytes = self.post(
            &url,
            body,
            vec![
                ("User-Agent", UA_WATCH.to_string()),
                ("cmpageid", "WatchMergePlayerActivity".to_string()),
                ("mconfig-info", WATCH_MCONFIG.to_string()),
                (
                    "Content-Type",
                    "application/x-www-form-urlencoded".to_string(),
                ),
                ("Accept-Encoding", "gzip".to_string()),
                ("Cookie", cookie),
            ],
        )?;
        let text = crypto::decrypt_eapi_body(&bytes)
            .ok_or_else(|| anyhow!("响应解密失败"))?;
        serde_json::from_str(&text).context("响应不是合法 JSON")
    }

    // ------------------------------------------------------------------ 登录

    /// 手机号 + 密码（weapi）
    pub fn login_cellphone(&mut self, phone: &str, password: &str, country_code: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("phone".to_string(), json!(phone));
        params.insert("countrycode".to_string(), json!(country_code));
        params.insert("password".to_string(), json!(crypto::md5_hex(password)));
        params.insert("rememberLogin".to_string(), json!("true"));
        self.weapi("/weapi/login/cellphone", params)
    }

    /// 邮箱 + 密码（weapi）
    pub fn login_email(&mut self, email: &str, password: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("username".to_string(), json!(email));
        params.insert("password".to_string(), json!(crypto::md5_hex(password)));
        params.insert("rememberLogin".to_string(), json!("true"));
        params.insert(
            "clientToken".to_string(),
            json!("1_jVUMqWEPke0/1/Vu56xCmJpo5vP1grjn_SOVVDzOc78w8OKLVZ2JH7IfkjSXqgfmh"),
        );
        self.weapi("/weapi/login", params)
    }

    /// 穿戴端发送短信验证码
    pub fn send_captcha(&mut self, phone: &str, country_code: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("cellphone".to_string(), json!(phone));
        params.insert("ctcode".to_string(), json!(country_code));
        params.insert("secrete".to_string(), json!(WATCH_SECRET));
        self.watch_eapi("/api/sms/captcha/sent", params)
    }

    /// 穿戴端验证码登录
    pub fn login_captcha(&mut self, phone: &str, captcha: &str, country_code: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("phone".to_string(), json!(phone));
        params.insert("countrycode".to_string(), json!(country_code));
        params.insert("captcha".to_string(), json!(captcha));
        self.watch_eapi("/api/login/cellphone", params)
    }

    pub fn account(&mut self) -> Result<Value> {
        let result = self.weapi("/weapi/w/nuser/account/get", Map::new());
        // 顺手把 uid 记进会话，供 user_playlists 兜底使用
        if let Ok(v) = &result {
            if let Some(uid) = v
                .get("profile")
                .and_then(|p| p.get("userId"))
                .and_then(Value::as_u64)
            {
                self.cookie.set_user_id(&uid.to_string());
            }
        }
        result
    }

    /// 歌曲评论
    ///
    /// 接口形如 `/weapi/v1/resource/comments/R_SO_4_<songId>`，
    /// 返回 `{total, more, hotComments:[...], comments:[...]}`。
    pub fn comments(&mut self, song_id: &str, offset: u32, limit: u32) -> Result<Value> {
        let rid = format!("R_SO_4_{song_id}");
        let path = format!("/weapi/v1/resource/comments/{rid}");
        let mut params = Map::new();
        params.insert("rid".to_string(), json!(rid));
        params.insert("offset".to_string(), json!(offset.to_string()));
        params.insert("limit".to_string(), json!(limit.to_string()));
        params.insert("total".to_string(), json!("true"));
        self.weapi(&path, params)
    }

    // ------------------------------------------------------------ 评论写操作
    //
    // 路径对照 NeteaseCloudMusicApi 的 module/comment*.js：
    // 那边写的是 `/api/...` + crypto=weapi，request 工具会把前缀 `/api` 换成 `/weapi`，
    // 所以这里直接写 `/weapi/...`。threadId 都是 `R_SO_4_<songId>`。

    fn song_thread(song_id: &str) -> String {
        format!("R_SO_4_{song_id}")
    }

    /// 点赞 / 取消点赞评论
    pub fn comment_like(&mut self, song_id: &str, comment_id: &str, like: bool) -> Result<Value> {
        let path = if like {
            "/weapi/v1/comment/like"
        } else {
            "/weapi/v1/comment/unlike"
        };
        let mut params = Map::new();
        params.insert("threadId".to_string(), json!(Self::song_thread(song_id)));
        params.insert("commentId".to_string(), json!(comment_id));
        self.weapi(path, params)
    }

    /// 发表评论
    pub fn comment_add(&mut self, song_id: &str, content: &str) -> Result<Value> {
        if content.trim().is_empty() {
            return Err(anyhow!("评论内容为空"));
        }
        let mut params = Map::new();
        params.insert("threadId".to_string(), json!(Self::song_thread(song_id)));
        params.insert("content".to_string(), json!(content.trim()));
        self.weapi("/weapi/resource/comments/add", params)
    }

    /// 回复某条评论
    pub fn comment_reply(&mut self, song_id: &str, comment_id: &str, content: &str) -> Result<Value> {
        if content.trim().is_empty() {
            return Err(anyhow!("回复内容为空"));
        }
        let mut params = Map::new();
        params.insert("threadId".to_string(), json!(Self::song_thread(song_id)));
        params.insert("commentId".to_string(), json!(comment_id));
        params.insert("content".to_string(), json!(content.trim()));
        self.weapi("/weapi/resource/comments/reply", params)
    }

    /// 删除自己发的评论
    pub fn comment_delete(&mut self, song_id: &str, comment_id: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("threadId".to_string(), json!(Self::song_thread(song_id)));
        params.insert("commentId".to_string(), json!(comment_id));
        self.weapi("/weapi/resource/comments/delete", params)
    }

    /// 某条评论的回复列表（楼层）。`time` 传 -1 表示从最新开始。
    pub fn comment_floor(
        &mut self,
        song_id: &str,
        parent_id: &str,
        time: i64,
        limit: u32,
    ) -> Result<Value> {
        let mut params = Map::new();
        params.insert("parentCommentId".to_string(), json!(parent_id));
        params.insert("threadId".to_string(), json!(Self::song_thread(song_id)));
        params.insert("time".to_string(), json!(if time <= 0 { -1 } else { time }));
        params.insert("limit".to_string(), json!(limit));
        self.weapi("/weapi/resource/comment/floor/get", params)
    }

    /// 生成扫码登录用的 unikey
    ///
    /// 返回 `{"code":200,"unikey":"..."}`，二维码内容为
    /// `https://music.163.com/login?codekey=<unikey>`。
    pub fn qr_create(&mut self) -> Result<Value> {
        let mut params = Map::new();
        params.insert("type".to_string(), json!("1"));
        self.weapi("/weapi/login/qrcode/unikey", params)
    }

    /// 轮询扫码状态
    ///
    /// `800` 过期 / `801` 等待扫码 / `802` 已扫码待确认 / `803` 登录成功（同时下发 MUSIC_U）
    pub fn qr_check(&mut self, key: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("key".to_string(), json!(key));
        params.insert("type".to_string(), json!("1"));
        self.weapi("/weapi/login/qrcode/client/login", params)
    }

    // ------------------------------------------------------------------ 音乐

    pub fn user_playlists(&mut self, uid: &str) -> Result<Value> {
        // uid 传空时从 cookie 里的 userId 兜底，避免「看不到收藏」
        let uid = {
            let raw = uid.trim();
            if raw.is_empty() || raw == "0" {
                self.cookie.user_id().unwrap_or_default()
            } else {
                raw.to_string()
            }
        };
        if uid.is_empty() {
            return Err(anyhow!("未登录或拿不到 uid"));
        }

        let mut params = Map::new();
        params.insert("uid".to_string(), json!(&uid));
        params.insert("limit".to_string(), json!("1000"));
        params.insert("offset".to_string(), json!("0"));

        let has_list = |v: &Value| v.get("playlist").and_then(Value::as_array).map(|a| !a.is_empty()).unwrap_or(false);

        let weapi = self.weapi("/weapi/user/playlist", params.clone());
        if let Ok(v) = &weapi {
            if has_list(v) {
                let mut out = v.clone();
                if let Some(m) = out.as_object_mut() {
                    m.insert("_via".to_string(), json!("weapi"));
                }
                return Ok(out);
            }
        }

        // 穿戴端 eapi 兜底：风控 / 接口变更时 weapi 经常返回空
        match self.eapi("/api/user/playlist", params) {
            Ok(v) => {
                let mut out = if has_list(&v) { v } else { weapi? };
                let via = if has_list(&out) { "eapi" } else { "weapi" };
                if let Some(m) = out.as_object_mut() {
                    m.insert("_via".to_string(), json!(via));
                    m.insert("_uid".to_string(), json!(&uid));
                }
                Ok(out)
            }
            Err(e) => weapi.map_err(|e2| anyhow!("weapi: {e2}; eapi: {e}")),
        }
    }

    pub fn playlist_detail(&mut self, id: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("id".to_string(), json!(id));
        params.insert("n".to_string(), json!("10000"));
        params.insert("s".to_string(), json!("8"));
        self.eapi("/api/v6/playlist/detail", params)
    }

    pub fn song_url(&mut self, ids: &[String], quality: Quality) -> Result<Value> {
        let mut params = Map::new();
        params.insert("ids".to_string(), json!(serde_json::to_string(ids)?));
        params.insert("level".to_string(), json!(quality.as_level()));
        params.insert("encodeType".to_string(), json!(quality.encode_type()));
        self.eapi("/api/song/enhance/player/url/v1", params)
    }

    pub fn song_detail(&mut self, ids: &[String]) -> Result<Value> {
        // c 里要的是 {"id": 数字}，历史上有些端还要求顶层 ids 字段，两个都给最稳
        let c: Vec<Value> = ids
            .iter()
            .map(|id| json!({ "id": id.parse::<i64>().unwrap_or(0) }))
            .collect();
        let mut params = Map::new();
        params.insert("c".to_string(), json!(serde_json::to_string(&c)?));
        params.insert("ids".to_string(), json!(serde_json::to_string(&c)?));
        self.weapi("/weapi/v3/song/detail", params)
    }

    pub fn lyric(&mut self, id: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("id".to_string(), json!(id));
        params.insert("lv".to_string(), json!("-1"));
        params.insert("kv".to_string(), json!("-1"));
        params.insert("tv".to_string(), json!("-1"));
        self.weapi("/weapi/song/lyric", params)
    }

    /// 心动模式（智能播放）
    ///
    /// 对照 NeteaseCloudMusicApi 的 module/playmode_intelligence_list.js：
    /// `/api/playmode/intelligence/list`，参数 songId / type / playlistId / startMusicId / count。
    /// 返回 `{code, data:[{...song...}]}`，data 里是完整歌曲对象。
    pub fn heart_mode(
        &mut self,
        song_id: &str,
        playlist_id: &str,
        count: u32,
    ) -> Result<Value> {
        let mut params = Map::new();
        params.insert("songId".to_string(), json!(song_id));
        params.insert("type".to_string(), json!("fromPlayOne"));
        params.insert("playlistId".to_string(), json!(playlist_id));
        params.insert("startMusicId".to_string(), json!(song_id));
        params.insert("count".to_string(), json!(count));
        self.weapi("/weapi/playmode/intelligence/list", params)
    }

    /// 歌手详情：热门 50 首（`/weapi/v1/artist/{id}` → `hotSongs`）
    /// 歌手歌曲。
    ///
    /// 原来只请求 `/weapi/v1/artist/{id}`，真机实测返回 `404 接口未找到`——
    /// 也就是「查看歌手」这条路径一直是坏的（不报错，只是永远空列表）。
    /// 对照参考实现的 `artist_songs.js`：正确端点是 `v1/artist/songs` + 参数 id，
    /// 返回 `songs`；老的 `v1/artist/{id}` 返回 `hotSongs`，留作兜底。
    pub fn artist_songs(&mut self, id: &str) -> Result<Value> {
        let mut params = Map::new();
        params.insert("id".to_string(), json!(id));
        params.insert("private_cloud".to_string(), json!("true"));
        params.insert("work_type".to_string(), json!("1"));
        params.insert("order".to_string(), json!("hot"));
        params.insert("offset".to_string(), json!("0"));
        params.insert("limit".to_string(), json!("50"));

        let has_songs = |v: &Value| -> bool {
            ["songs", "hotSongs"].iter().any(|key| {
                v.get(*key)
                    .and_then(Value::as_array)
                    .map(|a| !a.is_empty())
                    .unwrap_or(false)
            })
        };

        let primary = self.weapi("/weapi/v1/artist/songs", params);
        if let Ok(v) = &primary {
            if has_songs(v) {
                return Ok(v.clone());
            }
        }
        let fallback = format!("/weapi/v1/artist/{id}");
        match self.weapi(&fallback, Map::new()) {
            Ok(v) if has_songs(&v) => Ok(v),
            // 两条都没歌时返回第一条的结果，错误信息更有意义
            _ => primary,
        }
    }

    /// 专辑详情：曲目列表。
    ///
    /// 真机实测 weapi 形态的 `/weapi/v1/album/{id}` 返回 404，所以再走一次
    /// 穿戴端 eapi 通道兜底（和 `user_playlists` 同样的双通道做法）。
    pub fn album(&mut self, id: &str) -> Result<Value> {
        let has_songs = |v: &Value| -> bool {
            v.get("songs")
                .and_then(Value::as_array)
                .map(|a| !a.is_empty())
                .unwrap_or(false)
        };
        let path = format!("/weapi/v1/album/{id}");
        let weapi_result = self.weapi(&path, Map::new());
        if let Ok(v) = &weapi_result {
            if has_songs(v) {
                return Ok(v.clone());
            }
        }
        let eapi_path = format!("/api/v1/album/{id}");
        match self.eapi(&eapi_path, Map::new()) {
            Ok(v) if has_songs(&v) => Ok(v),
            _ => weapi_result,
        }
    }

    /// 分类搜索。
    ///
    /// 真机实测 `/weapi/cloudsearch/get/web` 返回 `code:400`（参数错误），
    /// 参考实现的 `cloudsearch.js` 用的是 `cloudsearch/pc`，所以先试 pc、再退回 get/web。
    ///
    /// type：1 单曲 / 1000 歌单 / 100 歌手 / 10 专辑
    pub fn search_type(
        &mut self,
        keyword: &str,
        kind: u32,
        offset: u32,
        limit: u32,
    ) -> Result<Value> {
        let mut params = Map::new();
        params.insert("s".to_string(), json!(keyword));
        params.insert("type".to_string(), json!(kind));
        params.insert("offset".to_string(), json!(offset));
        params.insert("limit".to_string(), json!(limit));
        params.insert("total".to_string(), json!("true"));

        let pc = self.weapi("/weapi/cloudsearch/pc", params.clone());
        if let Ok(v) = &pc {
            if v.get("result").is_some() {
                return Ok(v.clone());
            }
        }
        self.weapi("/weapi/cloudsearch/get/web", params)
    }

    /// 我的音乐云盘列表
    ///
    /// 对照 NeteaseCloudMusicApi 的 module/user_cloud.js：
    /// `/api/v1/cloud/get` + weapi → `/weapi/v1/cloud/get`，参数 limit / offset。
    /// 返回 `{data:[{songId, songName, artist, album, simpleSong:{...}}], count, size}`。
    /// 云盘歌曲能正常走 songUrl 播放（它是你自己的文件，不涉及版权限制）。
    pub fn user_cloud(&mut self, limit: u32, offset: u32) -> Result<Value> {
        let mut params = Map::new();
        params.insert("limit".to_string(), json!(limit));
        params.insert("offset".to_string(), json!(offset));
        self.weapi("/weapi/v1/cloud/get", params)
    }

    /// 搜索热榜（热搜关键词）
    ///
    /// 对照 NeteaseCloudMusicApi 的 module/search_hot_detail.js：
    /// `/api/hotsearchlist/get` + weapi → 实际路径 `/weapi/hotsearchlist/get`，无参数。
    pub fn search_hot(&mut self) -> Result<Value> {
        self.weapi("/weapi/hotsearchlist/get", Map::new())
    }

    pub fn search(&mut self, keyword: &str, offset: u32, limit: u32) -> Result<Value> {
        let mut params = Map::new();
        params.insert("s".to_string(), json!(keyword));
        params.insert("type".to_string(), json!("1"));
        params.insert("offset".to_string(), json!(offset.to_string()));
        params.insert("limit".to_string(), json!(limit.to_string()));
        self.weapi("/weapi/search/get", params)
    }

    pub fn recommend_songs(&mut self) -> Result<Value> {
        let mut params = Map::new();
        params.insert("afresh".to_string(), json!("false"));
        self.weapi("/api/v3/discovery/recommend/songs", params)
    }

    pub fn recommend_playlists(&mut self) -> Result<Value> {
        self.weapi("/weapi/v1/discovery/recommend/resource", Map::new())
    }

    pub fn like(&mut self, id: &str, like: bool) -> Result<Value> {
        let mut params = Map::new();
        params.insert("alg".to_string(), json!("itembased"));
        params.insert("trackId".to_string(), json!(id));
        params.insert("like".to_string(), json!(if like { "true" } else { "false" }));
        params.insert("time".to_string(), json!("3"));
        self.weapi("/weapi/radio/like", params)
    }

    /// 我喜欢的音乐 id 列表。
    ///
    /// 接口是 `song/like/get`（参考实现里叫 likelist，weapi 形态即
    /// `/weapi/song/like/get`），只认 cookie，参数只要 uid；
    /// 之前用的 `/weapi/like/list` 根本不是网易的端点，请求必然失败，
    /// 所以界面上「有没有红心」一直退化成默认值。
    ///
    /// uid 传空时用 cookie 里的 userId 兜底。返回结构不同版本不一致，
    /// 这里原样返回，由 Kotlin 侧兼容 `ids` / `songs[].id` 两种形态。
    pub fn liked_songs(&mut self, uid: &str) -> Result<Value> {
        let uid = {
            let raw = uid.trim();
            if raw.is_empty() || raw == "0" {
                self.cookie.user_id().unwrap_or_default()
            } else {
                raw.to_string()
            }
        };
        let mut params = Map::new();
        params.insert("uid".to_string(), json!(uid));
        self.weapi("/weapi/song/like/get", params)
    }

    /// 上报播放记录（用于“听歌足迹”）
    pub fn scrobble(&mut self, id: &str, source_id: &str, time: u64) -> Result<Value> {
        let logs = json!([{
            "action": "play",
            "json": {
                "download": 0,
                "end": "playend",
                "id": id,
                "sourceId": source_id,
                "time": time,
                "type": "song",
                "wifi": 0,
                "source": "list",
                "mainsite": 1,
                "content": "",
                "mainId": id,
            }
        }]);
        let mut params = Map::new();
        params.insert("logs".to_string(), json!(serde_json::to_string(&logs)?));
        self.weapi("/weapi/feedback/weblog", params)
    }
}

impl Default for NcmClient {
    fn default() -> Self {
        Self::new()
    }
}

fn now_ms() -> u128 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis())
        .unwrap_or_default()
}

fn now_buildver() -> String {
    let ms = now_ms().to_string();
    ms[..ms.len().min(10)].to_string()
}

fn request_id() -> String {
    format!("{}_{:04}", now_ms(), rand::random::<u16>() % 1000)
}
