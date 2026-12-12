//! 网易云音乐接口加密实现。
//!
//! 与 NeteaseCloudMusicApi 保持一致：
//! * `weapi`  —— AES-128-CBC（两次）+ 无填充 RSA
//! * `eapi`   —— AES-128-ECB + md5 摘要拼接
//! * 响应解密 —— AES-128-ECB，可能再套一层 gzip

use std::io::Read;

use aes::Aes128;
use base64::engine::general_purpose::STANDARD as B64;
use base64::Engine;
use cipher::block_padding::Pkcs7;
use cipher::{BlockDecryptMut, BlockEncryptMut, KeyInit, KeyIvInit};
use md5::{Digest, Md5};
use num_bigint::BigUint;
use num_traits::Num;
use rand::Rng;

/// 固定 IV
const IV: &[u8; 16] = b"0102030405060708";
/// 第一次 AES 使用的固定 key
const PRESET_KEY: &[u8; 16] = b"0CoJUm6Qyw8W8jud";
/// linuxapi 使用的 key
const LINUX_API_KEY: &[u8; 16] = b"rFgB&h#%2?^eDg:Q";
/// eapi 使用的 key
const EAPI_KEY: &[u8; 16] = b"e82ckenh8dichen8";
/// weapi 随机密钥的字符集
const BASE62: &[u8] = b"abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
/// eapi 拼接分隔符
const EAPI_SEP: &str = "-36cd479b6b5-";
/// 网易云 RSA 公钥模数（1024 bit）
const RSA_MODULUS: &str = concat!(
    "e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725",
    "152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e03",
    "12ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce",
    "10b424d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece04",
    "62db0a22b8e7"
);

type Aes128CbcEnc = cbc::Encryptor<Aes128>;
type Aes128CbcDec = cbc::Decryptor<Aes128>;
type Aes128EcbEnc = ecb::Encryptor<Aes128>;
type Aes128EcbDec = ecb::Decryptor<Aes128>;

/// md5 十六进制小写
pub fn md5_hex(input: &str) -> String {
    let mut hasher = Md5::new();
    hasher.update(input.as_bytes());
    hex::encode(hasher.finalize())
}

fn aes_cbc_encrypt(data: &[u8], key: &[u8], iv: &[u8]) -> Vec<u8> {
    let mut buf = vec![0u8; data.len() + 16];
    buf[..data.len()].copy_from_slice(data);
    let out = Aes128CbcEnc::new_from_slices(key, iv)
        .expect("aes cbc key")
        .encrypt_padded_mut::<Pkcs7>(&mut buf, data.len())
        .expect("aes cbc encrypt");
    out.to_vec()
}

/// AES-128-CBC 解密（自动去 PKCS7 填充）
#[allow(dead_code)]
pub fn aes_cbc_decrypt(data: &[u8], key: &[u8], iv: &[u8]) -> Option<Vec<u8>> {
    let mut buf = data.to_vec();
    Aes128CbcDec::new_from_slices(key, iv)
        .ok()?
        .decrypt_padded_mut::<Pkcs7>(&mut buf)
        .ok()
        .map(|s| s.to_vec())
}

fn aes_ecb_encrypt(data: &[u8], key: &[u8]) -> Vec<u8> {
    let mut buf = vec![0u8; data.len() + 16];
    buf[..data.len()].copy_from_slice(data);
    let out = Aes128EcbEnc::new_from_slice(key)
        .expect("aes ecb key")
        .encrypt_padded_mut::<Pkcs7>(&mut buf, data.len())
        .expect("aes ecb encrypt");
    out.to_vec()
}

fn aes_ecb_decrypt(data: &[u8], key: &[u8]) -> Option<Vec<u8>> {
    let mut buf = data.to_vec();
    Aes128EcbDec::new_from_slice(key)
        .ok()?
        .decrypt_padded_mut::<Pkcs7>(&mut buf)
        .ok()
        .map(|s| s.to_vec())
}

fn url_encode(input: &str) -> String {
    let mut out = String::with_capacity(input.len());
    for b in input.bytes() {
        match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(b as char)
            }
            _ => out.push_str(&format!("%{:02X}", b)),
        }
    }
    out
}

/// 无填充 RSA（等价于 OpenSSL `RSA_NO_PADDING`）
fn rsa_encrypt(plain: &[u8]) -> String {
    let modulus = BigUint::from_str_radix(RSA_MODULUS, 16).expect("rsa modulus");
    let exponent = BigUint::from(65537u32);

    let mut padded = vec![0u8; 128usize.saturating_sub(plain.len())];
    padded.extend_from_slice(plain);

    let message = BigUint::from_bytes_be(&padded);
    let cipher = message.modpow(&exponent, &modulus);

    let bytes = cipher.to_bytes_be();
    let mut out = vec![0u8; 128usize.saturating_sub(bytes.len())];
    out.extend_from_slice(&bytes);
    hex::encode(out)
}

/// weapi 请求体：`params=...&encSecKey=...`
pub fn weapi(text: &str) -> String {
    let mut rng = rand::thread_rng();
    let secret_key: Vec<u8> = (0..16)
        .map(|_| BASE62[rng.gen_range(0..BASE62.len())])
        .collect();

    let stage1 = B64.encode(aes_cbc_encrypt(text.as_bytes(), PRESET_KEY, IV));
    let params = B64.encode(aes_cbc_encrypt(stage1.as_bytes(), &secret_key, IV));

    let mut reversed = secret_key.clone();
    reversed.reverse();
    let enc_sec_key = rsa_encrypt(&reversed);

    format!(
        "params={}&encSecKey={}",
        url_encode(&params),
        url_encode(&enc_sec_key)
    )
}

/// eapi 请求体：`params=<HEX>`
///
/// 注意 `path` 使用未替换的 `/api/...` 形式，与官方实现一致。
pub fn eapi(path: &str, text: &str) -> String {
    let digest = md5_hex(&format!("nobody{}use{}md5forencrypt", path, text));
    let data = format!("{}{}{}{}{}", path, EAPI_SEP, text, EAPI_SEP, digest);
    let params = hex::encode_upper(aes_ecb_encrypt(data.as_bytes(), EAPI_KEY));
    format!("params={}", url_encode(&params))
}

/// linuxapi 请求体：`eparams=<HEX>`
#[allow(dead_code)]
pub fn linuxapi(text: &str) -> String {
    let params = hex::encode_upper(aes_ecb_encrypt(text.as_bytes(), LINUX_API_KEY));
    format!("eparams={}", url_encode(&params))
}

/// 解密穿戴端 eapi 响应（原始二进制密文，可能 gzip）
pub fn decrypt_eapi_body(body: &[u8]) -> Option<String> {
    let plain = aes_ecb_decrypt(body, EAPI_KEY)?;
    Some(decode_maybe_gzip(plain))
}

/// 解密普通 eapi 响应（hex 密文）
#[allow(dead_code)]
pub fn decrypt_eapi_hex(body: &str) -> Option<String> {
    let raw = hex::decode(body.trim()).ok()?;
    let plain = aes_ecb_decrypt(&raw, EAPI_KEY)?;
    Some(decode_maybe_gzip(plain))
}

fn decode_maybe_gzip(data: Vec<u8>) -> String {
    if data.len() >= 2 && data[0] == 0x1f && data[1] == 0x8b {
        let mut decoder = flate2::read::GzDecoder::new(&data[..]);
        let mut out = String::new();
        if decoder.read_to_string(&mut out).is_ok() {
            return out;
        }
    }
    String::from_utf8_lossy(&data).into_owned()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn md5_matches_reference() {
        assert_eq!(md5_hex("123456"), "e10adc3949ba59abbe56e057f20f883e");
    }

    #[test]
    fn rsa_output_is_256_hex_chars() {
        let out = rsa_encrypt(b"abcdefghijklmnop");
        assert_eq!(out.len(), 256);
        assert!(out.chars().all(|c| c.is_ascii_hexdigit()));
    }

    #[test]
    fn eapi_round_trip() {
        let body = eapi("/api/song/enhance/player/url/v1", r#"{"ids":"[1]"}"#);
        let hex_part = body.trim_start_matches("params=");
        let raw = hex::decode(hex_part.replace("%3D", "")).unwrap();
        let plain = aes_ecb_decrypt(&raw, EAPI_KEY).unwrap();
        let text = String::from_utf8(plain).unwrap();
        assert!(text.starts_with("/api/song/enhance/player/url/v1-36cd479b6b5-"));
    }

    #[test]
    fn weapi_body_shape() {
        let body = weapi(r#"{"s":"hello"}"#);
        assert!(body.starts_with("params="));
        assert!(body.contains("&encSecKey="));
        let key = body.split("&encSecKey=").nth(1).unwrap();
        assert_eq!(key.len(), 256);
    }
}
