# 手表端网易云音乐（Wear OS / 华强北方形表）

UI 用 Miuix，协议与加密在 Rust 层（`libncm_core.so`），全部由 GitHub Actions 自动构建发布。

## v1.5.3 单一暗色主题 / 修文字看不见

- **不再跟随系统日间夜间**：主题父类从 `Theme.DeviceDefault` 改为 `Theme.Material.NoActionBar`，
  并关闭 `forceDarkAllowed`，只保留一套暗色
- **修「文字莫名其妙消失」**：Miuix 暗色默认值里 `onSurfaceContainerHigh = #666666`、
  `onSecondaryContainer = #7C7C7C`、`onSurfaceContainerVariant = #737373`，
  配近黑容器等于深灰压深灰。现在把 `on*` 全部显式设为白色系
- 正文统一黑底白字；次要说明文字用 `#9A9AA2`（对纯黑约 6.7:1）
- 评论区用户名用淡蓝 `#7FB6FF` 区分，正文纯白

## v1.5.2 使用协议（启动需同意）

- 新增 [TERMS.md](TERMS.md) 完整使用协议与免责声明
- **首次启动／协议版本升级后，必须先同意才能使用**：不同意直接退出应用
- 同意状态记录在本地（`Prefs.termsVersion`），改 `Prefs.TERMS_VERSION` 即可让全部用户重新确认
- 未同意前**不会发出任何网络请求**
- 「我的 → 使用协议」可随时回看（只读）
- 协议要点：AI 生成代码、非官方无授权、不含任何音乐内容、账号风控/封号风险自担、
  Cookie 明文存本地、无担保、责任限制、禁止商用与转售、与 GPL-3.0 的关系

## v1.5.1 评论点赞改成开关

- 评论点赞改为**点一次赞、再点一次取消**（`Comment` 新增 `liked` 字段，读接口返回的 `liked`）
- 已赞的评论在列表里显示「已赞 N」并高亮，进面板后按钮文字变成「取消赞」

## v1.5.0 播放页重做

- **播放页三段式**：`HorizontalPager`，左右滑动在「播放 / 歌词 / 评论」之间切换，顶部三个小圆点显示当前位置
- **封面和控制按钮放大**：封面 64dp → 104dp，主播放键做成 60dp 圆形按钮（图标 32dp），上一首/下一首 30dp
- **歌词可点击跳转**：点任意一句直接把进度 seek 到该句时间戳（当前句高亮 13sp）
- **评论支持互动**：点赞、回复、查看该条评论的回复楼层、发表新评论；回复框用 Miuix `TextField`
- 进播放页自动预拉歌词与评论，换歌自动刷新
- 新增 Rust 接口：`commentLike` / `commentAdd` / `commentReply` / `commentDelete` / `commentFloor`
  （路径对照 NeteaseCloudMusicApi 的 `module/comment*.js`，`threadId` 为 `R_SO_4_<songId>`）

## v1.4.1 修复

- **首页推荐歌单没有图片**：`/weapi/v1/discovery/recommend/resource` 返回的封面字段是 `picUrl`，而用户歌单/歌单详情返回的是 `coverImgUrl`。之前只读 `coverImgUrl`，导致首页「推荐歌单」卡片全部无图。现已兼容 `coverImgUrl → picUrl → coverUrl`，并在 `trackCount` 缺失时回退 `playCount`。

## v1.4.0 修复

- **音乐无法播放**：根因是 targetSdk 36 默认禁止明文流量，而网易云音频直链是 `http://m10.music.126.net/...`。已放行 cleartext 并新增 `network_security_config.xml`；播放器改用 `DefaultHttpDataSource` 补齐 UA / Referer / Cookie（缺这些会被 CDN 判 403）。
- **歌单 / 封面图片不显示**：图片下载从 `URL.openStream()` 改为走 Rust 的 `fetchBytes`，可访问 http 直链、带 UA/Referer/Cookie；系统栈仅作兜底。
- **看不到自己的收藏**：两个独立原因——
  1. 代码里有 `userPlaylists()` 但没有任何界面入口，已新增「我的 → 我的收藏」和首页「我的歌单」页签（空态可点击重试）；
  2. `user_id()` 误把登录 token `MUSIC_U` 当 uid 返回，用它请求歌单接口只会拿到空列表。已改为读 cookie 的 `userId`，并在 `account()` 成功时回填，`PERSISTED` 补上 `userId` 防重启丢失。
- **网络请求内置根证书**：Rust 侧显式使用 `rustls-tls-webpki-roots`（内置 Mozilla 根证书），不依赖设备系统信任库——魔改 ROM 上系统 CA 常被删减或过期。

## 安装

签名从 v1.2.0 起固定，直接安装即可覆盖升级：

```
SHA1   44:88:E5:CA:40:31:B7:66:1D:39:AA:B4:21:32:80:65:E1:91:F6:AA
SHA256 51:F8:B4:0C:11:A8:3D:B8:D7:25:A2:AA:70:87:AA:69:CE:99:48:33:79:68:F3:F2:92:33:11:20:8E:36:46:E1
```

## 历史版本

| 版本 | 说明 |
|---|---|
| v1.0.0 | 首个可用版本：登录 / 首页 / 歌单 / 播放 / 歌词 / 搜索 |
| v1.1.0 | 扫码登录、后台播放（Media3 前台服务 + MediaSession） |
| v1.2.0 | 固定签名密钥，支持覆盖升级 |
| v1.3.0 | 真机适配：等比自适应放大、修复渲染发虚、R 角边缘留白可调 |
| v1.4.0 | 修复封面 / 播放 / 收藏，网络请求改用内置根证书 |
| v1.4.1 | 修复首页推荐歌单封面字段（picUrl / coverImgUrl 兼容） |
| v1.5.0 | 播放页三段滑动、大按钮、歌词可点、评论互动 |
| v1.5.1 | 评论点赞改为可取消的开关 |
| v1.5.2 | 新增使用协议，启动需同意 |
| v1.5.3 | 单一暗色主题 + 修文字对比度（看不见字）|
