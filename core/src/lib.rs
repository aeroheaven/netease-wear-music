//! `ncm-core` —— 手表端网易云音乐 API 核心库。
//!
//! * [`crypto`]：weapi / eapi 加密与响应解密
//! * [`api`]：接口封装，统一返回 [`serde_json::Value`]
//! * [`session`]：登录态（cookie）管理
//! * `jni_bridge`：Android JNI 入口（单入口 + JSON 协议）
//!
//! 之所以把网络与加密放在 Rust 里：加密流程与 NeteaseCloudMusicApi 完全一致，
//! 用 Rust 实现可以逐字节对齐参考实现，同时避免在 Kotlin 侧重复实现 AES/RSA。

pub mod api;
pub mod crypto;
pub mod session;

#[cfg(target_os = "android")]
mod jni_bridge;

pub use api::{NcmClient, Quality};
