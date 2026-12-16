# 网易云音乐 · 手表版

> ## ⚠️ 本项目由 AI 编写，不适合学习使用
>
> 这份代码**从头到尾都是 AI 生成的**：架构选型、Rust 加密实现、Compose 界面、Gradle/CI 配置，都是 AI 一次性写出来的产物，
> 没有人逐行审阅过，也谈不上经过工程实践检验。**不要把它当作 Kotlin / Rust / Android 的学习范例。**
>
> - 代码风格前后不一致，命名随意，很多处是「能跑就行」的写法
> - 没有测试覆盖，错误处理是事后补的
> - 部分实现（加密、接口参数）是对照公开仓库试出来的，**不保证正确或长期有效**
> - 想学 Kotlin/Rust/Compose，请去看官方文档与成熟开源项目，不要看这个

给 Wear OS 手表的第三方网易云音乐客户端。**UI 用 [Miuix](https://github.com/compose-miuix-ui/miuix)（小米 HyperOS 设计语言），接口层用 Rust 实现。**

> 面向极小屏幕（192~227dp 圆形表盘）重做了排版：没有 56dp 的 TopAppBar、没有大标题、没有多余的留白，
> 所有字号按手机版的 0.55~0.75 倍缩放，触控区 ≥ 38dp。

| 首页 | 歌单 | 播放 | 评论 |
| --- | --- | --- | --- |
| tab + 横滑卡 + 热播列表 | 一行一首，双行省略 | 圆形封面 + 播放控制 | 热门置顶，4 行截断 |

> **再次声明：本项目由 AI 编写，仅供自用，不具备学习参考价值。**
>
> 使用前请阅读 **[使用协议与免责声明（TERMS.md）](TERMS.md)**——首次启动应用也会强制要求你同意。

## 特性

- **Android 8.0+（API 26）**，`uses-feature android.hardware.type.watch`，只装手表
- **后台播放**：`MediaSessionService` 前台服务，熄屏 / 退出应用继续放，出现在系统媒体控制和表盘媒体卡片
  - `setWakeMode(WAKE_MODE_NETWORK)`：熄屏时不掐网络，避免缓冲卡死
  - 音频焦点自动让出（来电、其它应用播放）
  - 拔出耳机 / 断开蓝牙自动暂停（`setHandleAudioBecomingNoisy`）
  - 通知栏可上一首 / 播放暂停 / 下一首，点通知直接回到播放页
- **Rust 核心**：weapi / 穿戴端 eapi 加密、Cookie 会话、全部网络请求都在 Rust 侧，JNI 单入口调用
- **列表不加载歌曲图片**：歌曲行只有序号（播放中那行换成小动画），首页横滑大卡用图标 + 渐变——
  手表上「列表 × 歌曲封面」是请求 + base64 + 解码最集中的地方，断掉它就是最大的流畅度来源；
  歌曲图只在播放页、歌曲操作弹窗、底部迷你条（当前播放，整屏 1 张）加载
- **滑动期间暂停图片解码**：歌单封面照常显示（识别歌单主要靠它），但惯性滚动的帧里一张都不解，
  停下再补（`TrackScrollForImages`，带 1.2s 兜底）。流量紧张可在「我的 → 显示 → 歌单显示封面」关掉
- **UI 组件半自研**：高频的 `Text` / `Icon` / `Card` / `IconButton` / 进度指示来自 `ui/mini/Mini.kt`（`ui/mini/`），
  去掉 Miuix 给每个节点的 interactionSource、semantics 分组与每帧 TextStyle 分配；
  `TextField` / `Slider` / `Switch` / `Button` 继续用 Miuix——不在滚动路径上，没必要重写
- **界面比例可手动调**：80% ~ 180%，缩放的是 `Density`，dp 和 sp 一起变，布局不会错位；另有「边缘留白」应对四角 R 角裁切
- **仿手机版首页**：频道 tab（推荐/歌单/榜单）→ 横滑大卡（每日推荐/热歌榜/飙升榜）→ 推荐歌单横滑 → 近期云村热播，底部迷你播放条 + 首页/搜索/我的
- **播放页三段式**：左右滑动切换「播放 / 歌词 / 评论」，歌词点一句即跳到该进度，评论可点赞 / 回复 / 看回复楼层 / 删除 / 原位加载更多
- **滑动期不刷进度**：歌词页量化到 500ms、迷你播放条在任何列表滚动时冻结，避免和手势抢帧
- **按手表手指尺寸标定操作区**：播放 66dp、收藏与上下首 44~46dp 圆钮、返回 34dp、歌曲行「⋯」30dp、评论操作 ≥10×9dp —— 不是把手机布局缩一圈
- **返回键在杂牌固件上也生效**：`MainActivity` 直接拦截 `ESCAPE / MENU / STEM_* / HEADSETHOOK`
  这些被华强北固件当返回用、却不会进 `OnBackPressedDispatcher` 的按键；标准 `KEYCODE_BACK`
  仍走 dispatcher（避免 down/up 各退一层）。返回栈本身是进程级单例 `Nav`，不依赖 Activity 生命周期
- **返回栈会存档**：熄屏后进程被回收，亮屏回到你离开的那一页而不是首页（`Prefs.navHistory`）；播放队列已失效时不会恢复成空白播放页
- **长按歌曲面板**：长按任意歌曲（或播放页封面）弹出操作面板 —— 喜欢、**心动模式**、播放队列、歌手页、专辑页
- **心动模式**：`/weapi/playmode/intelligence/list`，以当前歌为种子生成一串「听完还想听」并直接接管队列；
  入口有首页卡片、播放页胶囊、长按面板三处，非歌单场景自动退回每日推荐并说明
- **播放队列页**：播放页「队列 i/n」进入，点任意一首直接跳位，不重新解析地址
- **听歌上报**：单首播放满 30 秒自动 `scrobble`，云村「听歌排行」会真实增长
- **评论区**：`/weapi/v1/resource/comments/R_SO_4_<id>`，热门评论带「热」角标，显示点赞数、相对时间、回复对象，
  可点赞 / 回复 / 看回复楼层 / 删除自己的评论 / 加载更多
- **音质可选**：标准 128k / 较高 192k / 极高 320k / 无损 / Hi-Res，
  账号权限不够时自动降档并在设置页显示「实际音质」
- **播放失败会说人话**：断网 / 地址失效 / 解码失败都会翻译成提示，不会静默没声
- **四种登录**
  - **扫码**（默认）：手表出码（132dp，圆表盘内接正方形安全区），手机网易云 App 扫一扫，2s 轮询 `800/801/802/803`
  - **验证码**：走穿戴端 eapi 发短信，绕开 PC 端风控 `-462`
  - **邮箱**：邮箱 + 密码（`/weapi/login`），没有绑定手机号时用这个
  - **Cookie**：粘贴 `MUSIC_U=...` 兜底

## 架构

```
┌────────────────────────── app（Kotlin / Compose） ──────────────────────────┐
│  MainActivity → NcmApp（自建返回栈）                                          │
│    ├─ ui/Nav.kt           Screen 枚举 + 自建返回栈 push/pop/reset             │
│    ├─ ui/*Controller.kt   Recommend / Comment / Search 三个状态机             │
│    ├─ ui/screens/*        Login / Home / PlaylistList / SongList / Settings   │
│    │                     NowPlaying 骨架 + PlayerPage / LyricsPage /          │
│    │                     CommentsPage / SongActionSheet / Terms               │
│    ├─ ui/Theme.kt         手表专用 TextStyles（整体缩小）                      │
│    ├─ data/NcmRepository  协程 + JSON 解析                                  │
│    ├─ data/NcmBridge      JNI 单入口 nativeCall(method, argsJson)            │
│    ├─ player/            PlaybackService(MediaSessionService) + PlayerHolder │
│    │                     + PlayerNetwork（播放直链 UA/Cookie，登录后即时刷新）  │
│    └─ ui/components/*    WatchScreen / SongRow / NavRow / RemoteImage         │
└───────────────────────────────────┬─────────────────────────────────────────┘
                                    │ JNI（JSON 进 / JSON 出）
┌───────────────────────────────────▼─────────────────────────────────────────┐
│ core（Rust，编译成 libncm_core.so）                                          │
│    crypto.rs   AES-128-CBC×2 + 无填充 RSA（weapi） / AES-128-ECB（eapi）      │
│    api.rs      /weapi/login/cellphone、/eapi/v6/playlist/detail …            │
│    session.rs  MUSIC_U / __csrf 等 Cookie 管理                               │
│    jni_bridge  方法分发 + panic 兜底                                          │
└─────────────────────────────────────────────────────────────────────────────┘
```

为什么 UI 不用 Rust：Miuix 是 Compose Multiplatform 库（Kotlin），手表端又必须走
Wear 的媒体会话体系（`MediaSessionService` / `MediaController`），这些都在 Android 框架侧。
所以采用 **Kotlin 负责渲染与播放、Rust 负责协议与加密** 的分工。

## 构建

### 本地

需要 JDK 17、Android SDK（compileSdk 36）、NDK 27、Rust 1.85+。

```bash
# 1. 交叉编译 Rust 核心
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk
cd core
cargo ndk -t arm64-v8a -t armeabi-v7a -o ../app/src/main/jniLibs build --release

# 2. 打包 APK
cd ..
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

### GitHub Actions

推送到 `main` 自动构建，在 Actions 页面下载 `netease-wear-music-debug` 产物即可。

## 签名

仓库里带了一个**固定签名密钥** `keystore/ncm-wear.jks`（alias `ncmwear`，口令 `ncmwear2026`，有效期到 2056 年），
debug 与 release 都用它签名，所以每次 CI 产物签名一致，可以直接覆盖安装升级，不用先卸载。

证书指纹（可用 `keytool -printcert -jarfile app-debug.apk` 自行核对）：

```
SHA1:   44:88:E5:CA:40:31:B7:66:1D:39:AA:B4:21:32:80:65:E1:91:F6:AA
SHA256: 51:F8:B4:0C:11:A8:3D:B8:D7:25:A2:AA:70:87:AA:69:CE:99:48:33:79:68:F3:F2:92:33:11:20:8E:36:46:E1
```

> 这是公开仓库的自用分发密钥，任何拿到仓库的人都能签出同名应用 —— 不要用它保护任何敏感数据。

## 安装

```bash
adb install -r app-debug.apk
```

手表需开启 ADB 调试（开发者选项 → 无线调试）。

## 使用

1. 打开应用，默认停在 **扫码登录** 页，手表上直接出二维码
2. 手机打开网易云音乐 App → 右上角「扫一扫」→ 对准手表 → 手机上点确认
3. 手表检测到 `803` 自动进入首页
4. 首页选「每日推荐 / 我的歌单 / 推荐歌单」，点歌即播

> 扫不动的话（手表反光/亮度低），点「改用验证码登录」；再不行用 Cookie 兜底。
> 手机号+密码在部分网络环境会被风控拦截（`-462`），这也是把验证码放在前面的原因。

## 目录

```
.
├── app/                          Android 应用（Kotlin + Compose + Miuix）
│   └── src/main/java/com/aeroheaven/neteasewear/
│       ├── MainActivity.kt
│       ├── data/                 NcmBridge / NcmRepository / Prefs / Models
│       ├── player/               PlaybackService / PlayerHolder
│       └── ui/                   Theme / NcmApp / components / screens
├── core/                         Rust 核心库（libncm_core.so）
│   └── src/                      crypto.rs / api.rs / session.rs / jni_bridge.rs
└── .github/workflows/android.yml CI：交叉编译 + 出包
```

## 屏幕适配（华强北实机调优）

目标设备主要是华强北的方形表盘手表，四角带 R 角，且这类面板经常把 360×360 报成 160dpi。

- `DESIGN_WIDTH_DP = 227f`：以 Wear OS 官方表盘宽度为基准，实际用 `fitScale()` 按屏幕短边等比放大（0.8~2.2 夹紧），否则内容只占屏宽 60% 左右、看起来字很小
- 缩放的是 `LocalDensity`（dp 与 sp 同步），属于重新布局而不是位图拉伸，所以不会变糊
- `LocalEdgeInset`：全局边缘留白，默认 10dp，可在设置里 0~24dp 调节，给四角 R 角让位
- `AndroidManifest` 不声明 `configChanges="density"`：声明后系统会按旧密度渲染窗口再整屏拉伸，这是「看着发虚」的主要原因
- `supports-screens anyDensity=true` + `uses-feature watch required=false`：兼容不声明 watch feature、密度上报异常的表盘
- 封面图按显示尺寸 × 密度请求对应像素（不再统一 `200y200` 后本地放大）

## 版本与变更

更新内容不写在本 README 里：

- **历史变更** → [CHANGELOG.md](CHANGELOG.md)
- **本次发布内容** → [RELEASE_NOTES.md](RELEASE_NOTES.md)（也是每个 Release 的正文）
- **下载** → [Releases](../../releases)

签名指纹（各版本一致，可直接覆盖安装）：

```
SHA1:   44:88:E5:CA:40:31:B7:66:1D:39:AA:B4:21:32:80:65:E1:91:F6:AA
SHA256: 51:F8:B4:0C:11:A8:3D:B8:D7:25:A2:AA:70:87:AA:69:CE:99:48:33:79:68:F3:F2:92:33:11:20:8E:36:46:E1
```

## 已知限制

- 只做了单曲 / 歌单粒度播放，没有做本地下载缓存
- 歌词是逐行 LRC，没有做逐字歌词
- VIP / 版权受限歌曲会返回空地址，队列里会被自动跳过

## 免责声明

本项目仅供个人学习 Kotlin/Rust 混合开发与 Compose 手表适配，**不提供任何音乐内容**。
接口来自网易云音乐官方，音乐版权归网易云音乐及版权方所有。请勿用于商业用途。

加密算法实现参考了 [gmg137/netease-cloud-music-api](https://github.com/gmg137/netease-cloud-music-api)（GPL-3.0）。

## License

GPL-3.0-or-later，见 [LICENSE](LICENSE)。
## CI 构建为什么快一点了

一次 main 推送的耗时大致是这样分配的（`ubuntu-latest`，实测）：

| 步骤 | 冷缓存 | 命中缓存 |
|---|---|---|
| Install SDK components | 25s | 25s（runner 已预装，只补缺失） |
| Restore prebuilt native libs | miss | **hit → 下面两步全跳过** |
| Install cargo-ndk | 24s | 0s |
| Build Rust core（arm64 + armv7） | 61s | 0s |
| Build APK | 47s | ~45s |

关键做法：

- `app/src/main/jniLibs` 以 `core/src/** + Cargo.toml + Cargo.lock` 的哈希为 key 缓存，
  **只改 Kotlin 时整段 Rust 流程不跑**
- Rust 用 `lto = "thin"` + `codegen-units = 16`：fat LTO 只省几十 KB，每轮多等两三分钟
- 只编 `arm64-v8a` / `armeabi-v7a`（手表真机全是 ARM），APK 直接小 2.7MB
- `org.gradle.configuration-cache` + `kotlin.compiler.execution.strategy=in-process` + 复用 daemon
- Gradle 依赖与 wrapper 走 `actions/cache`，顺带挡住 Runner 到 Maven 的网络抖动

