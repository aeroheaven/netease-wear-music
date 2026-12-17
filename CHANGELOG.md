# 变更记录 · Changelog

> 每个 Release 的正文只写**本次**改动（见 [RELEASE_NOTES.md](RELEASE_NOTES.md)），
> 完整历史集中在这里。README 不记录更新内容。

最新版本：**v1.9.16**

---

## v1.9.16 修「封面明明能下，却被标成取图失败」

真机（FuRuiMi FRM_Watch / Android 8.1 / 320×385 @160dpi）连调试服务查出来的：

- `downloadCover` 里 `decodePermits.tryAcquire(6s)` **排队超时返回 null**，而调用方把 null
  一律当成「取图失败」写进 `failedAt` 冷却 60 秒 —— 手表上一屏十几张封面、同时只允许 4 张解码，
  后面几张排队超时是常态。日志里三张图在 5ms 内连续报失败就是这个特征
  （我从这边直接 curl 那三个 URL，`?param=100y100` 返回 200 / image/jpg / 2.6KB，图是好的）
- 改成三态 `CoverResult`：`Ready` / `Broken`（真失败，才进冷却、才显示重试标记）/
  `Busy`（没排到队，退避重试 4 次，不标红、不写冷却）；许可等待 6s → 12s
- 调试服务加 `/perf?on=1` 远程开关帧率采样、`/logclear` 清日志，调试时我自己开自己读
- **连上真机逐个调用接口，又抓出三个坏端点**（都是不报错、只是永远空列表）：
  歌手 `v1/artist/{id}` → 404，改 `v1/artist/songs`（老的留兜底）；
  专辑 `v1/album/{id}` → 404，加 eapi 通道兜底；
  分类搜索 `cloudsearch/get/web` → 400，改 `cloudsearch/pc`（失败退回 get/web）。
  云盘 `userCloud` 正常（414 首）。Kotlin 侧歌手列表兼容 `songs` / `hotSongs`

顺带记录本轮真机验证通过的两件事：红心列表 `/weapi/song/like/get` 返回 `{code:200, ids:[...]}`
并同步到 **421 首**（此前恒为 0）；应用内下载的分段边界与单连接下载 **SHA256 逐字节一致**。

## v1.9.15 应用内下载并安装更新（默认多线程）

## v1.9.15 应用内下载并安装更新（默认多线程）

- Rust 新增 `download_to`：**默认 4 段并发 + Range 分段下载**，写进同一个文件的对应偏移
  （预分配长度，不需要合并临时分片）；服务器不支持 Range 或文件太小时自动退回单线程流式
- 用 `Range: bytes=0-0` 一次探明总长与是否可分段（不用 HEAD：GitHub 会 302 到签名 CDN，
  各家对 HEAD 处理不一致）；分段请求强制 `accept-encoding: identity`，
  否则 crate 的 gzip 特性会让 `Content-Length` 与 Range 不再是同一份字节
- **下载不进全局锁**：JNI 分发全程持有 `Mutex<NcmClient>`，19MB 下载几十秒会把切歌取地址、
  拉封面一起卡住，所以这里建一次性 client（同样带内置根证书）
- 进度：Rust 侧原子计数 + Kotlin 每 400ms 轮询（比分段乱序写文件长度准），关于页显示
  `12.4/19.5MB · 4 线程并发` 与进度条
- 完整性校验：比对 API 给的 `assets[].size`，长度不符 / 小于 200KB（被劫持成提示页）直接删掉重来
- 安装：`FileProvider` + `ACTION_VIEW`，新增 `REQUEST_INSTALL_PACKAGES` 权限与 `res/xml/file_paths.xml`；
  未授权「安装未知应用」时跳系统设置，跳不动就退回复制直链，不把用户堵死
- 关于页的下载卡片按状态变按钮：`下载 → 取消（下载中）→ 安装（完成）→ 重试（失败）`，
  失败与完成态都保留「复制直链到手机下载」兜底
- **每次打开不再回到上次的界面**：默认从首页开始。设置页新增「启动回到上次页面」开关（默认关），
  调试想直接落回某一页时可以打开

## v1.9.14 更新源可选 + 「我的 / 设置 / 关于」重排

- **检查更新支持选源**：关于页新增「更新源」行，三档循环 ——
  `自动`（先直连 `api.github.com`，不通再走镜像）/ `仅直连` / `仅镜像 gh-proxy.org`。
  选择持久化；发现新版时复制出去的直链会按当前源拼好前缀，toast 里说明这次走的哪条
- 镜像是实测筛过的：`ghproxy.net` 对 API 返回 403，`ghfast.top`、`mirror.ghproxy.com` 直接超时，
  只有 `gh-proxy.org` 的 API 与 release 下载都能通，所以内置它一个 + 保留手动切换
- 检查失败时把**每个源的失败原因**带出来（无响应 / 返回异常 + 开头 48 字节），
  被劫持成 HTML 限流页时能直接看出来
- **「我的」页拆分**：原来那一页堆了账号、歌单、云盘、音质、界面比例、边缘留白、封面开关、
  红心同步、帧率采样、最近按键、协议、关于、退出登录，要滑十几屏才够到退出。
  现在「我的」只留账号与内容（红心 / 收藏 / 云盘 / 最近播放 / 播放模式 / 睡眠定时 / 设置 / 关于 / 退出），
  显示与诊断类挪进新的**设置页**（比例、自适应、留白、音质、封面开关、重载封面、红心同步、帧率采样、最近按键），
  协议与版本信息归到**关于页**

## v1.9.13 调试服务从「只读」升级成「我能自己查」

- `/ping` 探活（返回版本与运行时长）
- `/logs?grep=net&limit=200` 按标签或内容过滤日志
- **`/call?method=recommendSongs&args={"limit":3}`**：远程调用 Rust 核心接口并返回**原始 JSON**
  （递归脱敏 token / cookie / password / mobile；`fetchBytes`、`getCookie`、`setCookie`、
  登录与登出类一律拒绝——前者等于把表变成通用代理，后者能碰凭据）
- 响应加 `Access-Control-Allow-Origin: *`，手机浏览器开个页面也能轮询
- 开发者页把三个接口路径直接列出来，方便你截图或复制给我

有了 `/call`，接口字段对不对、是不是被风控，我自己 curl 一次就知道，不用再来回让你截图。

## v1.9.12 播放页自适应 + 关于页 + 开发者模式

- **播放页在自动缩放下显示不全**（真机照片：底部三个胶囊被切掉半截）：原来是
  「封面固定 112dp + 一串固定间距」堆到底，density 一放大总高就超过屏幕。
  改成弹性分区——上半区 / 控制区各按 weight 分，封面边长取 `min(区高, 区宽, 112dp)`，
  控制按钮整组按剩余高度等比缩（下限 46/34dp），空间不够先缩封面，绝不把按钮顶出屏幕
- 新增**关于页**（我的 → 关于，原来那行是 `onClick = {}` 的死入口）：版本号 / build、
  检查更新（GitHub Releases 公开接口，发现新版直接把 APK 直链塞剪贴板）、使用条款、
  项目地址、运行环境（可复制）、AI 编写声明
- 新增**开发者模式**（关于页连点版本号 5 次解锁，状态持久化）：
  日志开关、帧率采样、HTTP 调试服务、**导出诊断全文到剪贴板**。
  按你的要求不在表上显示日志列表，只留导出
- 新增 `DebugLog`（内存环形 400 条）与 `DevServer`（`GET /status` 实时 JSON、`GET /logs` 纯文本）：
  接口耗时与失败原因、播放事件、切页、按键码、图片结果都会记录
- 帧率采样加**归因**：最坏那一帧前后 120ms 内的事件（贴图 / 切页 / 数据）会一起显示，
  变成 `611 帧 / 34 慢帧 / 最坏 182ms · 归因 贴图170x170×3 切页Songs`
- 卡顿相关的三处补充：位图 `prepareToDraw()`（把 GPU 纹理上传从渲染帧挪到 IO 线程）、
  贴图串行间隔 28ms → 72ms、首页大卡的渐变色 `remember(tint)` 缓存

## v1.9.11 定位并修掉「除了搜索页都卡」

- **每 2 秒一次全树重组**：`PlayerHolder.State` 里带着 `positionMs`，而 `NcmApp` 顶层 `collectAsState()`
  订阅着它 —— 粗同步（2s 一次）会把 position 写进 State，于是「数据类逐字段比较」必然判定内容变化并发布，
  整棵界面树每 2 秒重跑一次。把 `positionMs` 从 State 里删掉（进度早就是独立的 `PlayerHolder.positionMs` flow），
  现在只有真正换歌 / 暂停 / 断连才重组
- **歌曲行的无限旋转环**：正在播放那一行用的是 `rememberInfiniteTransition`，每帧重绘；只要当前播放的歌
  出现在列表里（首页、歌单、云盘、队列都会），整列表就得每帧陪它重画 —— 而搜索结果里通常没有当前这首歌，
  于是出现「只有搜索页不卡」。换成静态播放标记
- 新增**帧率采样**（我的 → 帧率采样）：默认关闭，点一下采 12 秒自动停，显示「N 帧 / M 慢帧 / 最坏 Xms」，
  把「有点卡」变成可比对的数字

## v1.9.10 收藏按账号取、历史瘦身、列表只渲染看得见的行

- **红心列表此前一直是空的**：Rust 里写的是 `/weapi/like/list`，这不是网易的端点，请求必然失败，
  于是播放页 / 长按面板的红心永远显示「未喜欢」。改成参考实现的 `likelist` = `/weapi/song/like/get`，
  返回 `{ids:[...], count:n}`
- 拉取时机从「进『我的』页」改成「进首页就拉」：原来挂在 `loadMine()` 里，而它有个
  「歌单已缓存就直接返回」的短路 —— 等于进过一次「我的」之后红心再也不刷新
- 新增全局 `LikesHolder`（`synced` 区分「没同步」与「没收藏」），歌曲行末尾开始显示红心标记；
  「我的」页新增「我喜欢的音乐」入口（用 `songDetail` 按 id 补出歌名）与「喜欢（红心）」同步状态行，失败可点重试
- 退出登录会清空红心缓存，避免下一个账号看到上一个人的收藏
- **历史记录换存储格式**：JSON → 一行一首的 `id|name|artist|durationMs|cover`，上限 50 → 40，
  去掉列表用不上的 `album`；40 条从 ~12KB 降到 ~3KB，读取也不再构造 JSONObject（旧格式自动迁移）；
  「最近播放」页新增「清空」按钮
- **列表只渲染视口附近**：`tightListState()` 用 Compose 1.10 的 `LazyLayoutCacheWindow`
  把视口外预渲染窗口从「前后各一整屏」收到 32dp（约一行），已套到首页 / 歌单 / 歌曲 / 搜索 /
  评论 / 我的 / 歌词 / 条款全部列表；顺手给所有 `items()` 补 `contentType` 让行复用真正生效
- `TrackScrollForImages` 改成可传多个列表状态：首页内嵌的两条横滑卡现在也能暂停图片加载

## v1.9.9 歌单封面改用低分辨率

- 档位 `150/260/380/480` → **`100/170/250/360`**，`RemoteImage` 默认 requestPx 300 → 170
- 各调用点按显示尺寸重标：歌单行 34/32dp → 100（原走 380 档，像素量 7%）、横滑卡 86dp → 170、
  迷你条/弹窗/头像 → 100、播放页 104dp → 250
- 100px 喂 34dp 方块仍是 1.5~3 倍过采样，肉眼无损；省下的全是流量、停手时的解码量与缓存占用

## v1.9.8 修「序号打印成 $ {index + 1}」

- `SongRow` 的序号文本误写成 `"${'$'}{index + 1}"`，模板没求值 → 屏幕显示字面量，
  且被 16dp 的列挤成四行竖排，把行高撑到三分之一屏（一屏只见两首歌）
- 改为 `(index + 1).toString()`，序号列加宽 20dp，`maxLines = 1` + `softWrap = false` 兜底
- 行内竖边距 6→4dp、行间距 4→3dp（首页/歌曲列表/搜索），每屏多 2~3 首

## v1.9.7 手搓组件层 + 滑动路径的隐形开销

- 新增 `ui/mini/Mini.kt`：`Text` / `Icon` / `Card` / `IconButton` / `InfiniteProgressIndicator`
  自建实现（同名同默认值，只换 import）；Miuix 只保留 `TextField` / `Slider` / `Switch` / `Button`
- 省掉的：每帧新建 TextStyle、每节点 interactionSource / rememberUpdatedState / semantics 分组 /
  悬停与焦点检测器、IconButton 的按压状态流订阅
- 播放页进度订阅下推到页内：歌词页量化到 500ms、手动翻歌词时冻结进度与自动滚动
- 迷你播放条在任何列表滚动期间不再写进度状态
- `RemoteImage` 改为在协程里等滚动停下（组合层零订阅），贴图经 Mutex 串行，每 ~28ms 一张
- 默认字号/行高对齐原 Miuix main（14sp/18sp），布局不变

## v1.9.6 列表里的歌曲图片彻底不加载

- 首页三张横滑大卡的封面原本取的是「该列表第一首歌」的 cover，属于歌曲图 →
  改为图标 + 渐变色块（每日推荐紫 / 心动粉红 / 热歌橙 / 飙升绿 / 新歌蓝），零请求零解码
- 心动模式卡片改成直接写「正在听 XXX」文字，歌曲信息反而比一张小封面更明确
- 加载歌曲图的位置收敛到三处：播放页大封面、歌曲操作弹窗、底部迷你播放条（当前播放，整屏只 1 张）
- 歌单/榜单封面保持默认加载；注释与开关文案对齐实际行为
- 图片请求尺寸归到 150/260/380/480 四档：以前同一张封面的 requestPx 各处随手写（130/250/300/340），
  缓存 key 不同会重复下载，归档后同尺寸复用，弱网下明显少一截图片流量

## v1.9.5 返回键真正修好

- 返回栈改为进程级单例 Nav，不再依赖 remember / Activity 生命周期
- Activity 拦截 ESCAPE / MENU / STEM_* / HEADSETHOOK 这些固件当返回用的键
- KEYCODE_BACK 保持标准 dispatcher 流程，避免 down+up 各退一层（一次按键退两级）
- 浮层通过 Nav.hasOverlay 让位，不与 Activity 抢返回

## v1.9.4 真机四项：收藏大按钮 / 触点全面放大 / 报错封面与重试 / 返回栈存档

- 播放页收藏改为 44dp 圆钮（未收藏蓝空心、已收藏红实心），点封面仍可收藏
- 播放 66、上下首 46、迷你条播放键 44、返回箭头 34、⋯ 30、评论操作 10x9 等触点放大
- 播放失败：保留封面 + 红色原因 + 「重试这首歌」/「换一首」；封面加载失败可点标记单独重载
- 修「从歌盘点歌不跳播放页」（有歌被跳过时跳转被错误分支吃掉）
- 歌单/榜单封面默认恢复显示（上一版关得过头了），开关改为可选的省流量模式
- 滚动暂停改用 `LazyListState.isScrollInProgress` + snapshotFlow（原 `onScrollStarted` 不在该版本 API 内）
- 返回栈存档到 Prefs，进程重建后回到离开的那一页；push 不再重复压同屏

## v1.9.3 真机三项：翻页不刷页 / 滚动暂停解图 / 搜索页单行无标题

- 评论翻页拆出 `moreLoading`，列表原位续加载；到底提示
- `Modifier.pauseImagesOnScroll()`：滚动期间完全不请求图片，1.2s 兜底
- 歌曲行/歌单行去掉 clip 与 Card 交互源
- 搜索页去掉「搜索」标题行，输入框用 label-as-placeholder 真正单行

## v1.9.2 列表不加载封面（可开关）

- 首页横滑卡、推荐歌单卡、我的歌单行、歌单列表页默认不再请求封面图，直接走占位
- 播放页大封面 / 长按面板 / 评论头像 / 用户头像照常加载
- 设置 → 显示 → 「列表加载封面」开关，默认关，可随时打开

## v1.9.1 真机反馈：心动模式信息补齐 / 长歌名跑马灯 / 卡顿优化

- 心动模式用 `/weapi/v3/song/detail` 补全名字、封面、时长；解析兼容多种字段形态
- `MarqueeText` 跑马灯（绘制层平移），播放页标题 / 迷你条 / 长按面板启用
- 播放进度拆成独立 StateFlow，轮询分级 200ms / 2s / 5s，顶层不再随进度重组
- 歌曲行去 Card 化，省掉每行的交互源与按压订阅
- 封面请求尺寸按密度重标 + 解码并发闸（4）+ 超大图降采样

## v1.9.0 自查轮：播放鉴权跟随登录态、音质降档、界面入口可见性

- 播放 cookie 每次下发队列前刷新（修复「先启动后登录 → VIP 播不出」）
- 播放器未就绪返回失败原因并自动重连，不再静默
- 音质自动降档 + 设置页显示实际音质；跳过不可播歌曲给出提示
- 歌曲行「⋯」按钮、播放页可点页签、加载更多评论、播放全部、重载封面
- 封面缓存按字节限流 + 并发去重 + 失败冷却；进度轮询自适应
- 修复推荐歌单把播放量当曲目数显示（「1.2亿 首」）
- 红心状态可见 + 取消喜欢（`/weapi/like/list`，兼容 ids/likes/songs 三种返回形态）
- 首页心动模式卡片；登录后立即拉取收藏与红心
- 播放失败原因冒泡到界面；退出登录清空队列停播
- 修 LazyColumn 重复 key 崩溃（同曲两次 / 热评重复）
- CI 构建失败自动重试 3 次
- 拆出 CommentController / SearchController / Nav

## v1.8.0 功能入口补齐：心动模式 / 长按面板 / 播放队列 / 听歌上报

- 心动模式接入 UI（播放页「心动」+ 长按面板），后端 `/weapi/playmode/intelligence/list`
- 长按歌曲面板：喜欢 / 心动模式 / 播放队列 / 歌手 / 专辑；首页、搜索、歌单页、播放页全部支持长按
- 播放队列页：`PlayerHolder.playAt(index)` 直接跳位
- `scrobble` 真正被调用：播放满 30 秒上报，修复「听歌排行不增长」
- 邮箱登录入口（`login_email` 早已实现，登录页现在可切过去）
- 搜索兜底 `/weapi/search/get`、登录态兜底 `isLoggedIn`
- 封面加载失败/加载中显示音符占位
- 歌词译文 1.2s 就近对齐；无译文时给出说明
- `scrobble` 改传实际播放秒数，补 `mainsite` / `content`
- Rust 核心未加载时启动提示
- 删除被三段式播放页取代的 PlayerScreen / CommentsScreen / LyricsScreen

## v1.7.0 云盘 / 分类搜索 / 歌手专辑页 / 最近播放

- 我的云盘：列表 + 播放
- 搜索分类：单曲 / 歌单 / 歌手 / 专辑
- 歌手页、专辑页（复用歌曲列表页）
- 最近播放：本地 50 首
- 删除自己的评论

## v1.6.0 播放模式 / 睡眠定时 / 歌词翻译

- 播放模式：顺序 / 单曲 / 列表 / 随机，写入 `MediaSession` 并持久化
- 睡眠定时：15/30/60/90 分钟，到点暂停
- 歌词翻译：`tlyric` 双语显示，点击跳转保持不变

## v1.5.4 热榜 / 页签状态 / 修 Card 外文字不可见

- 修「首页歌单名不显示」：Miuix `LocalContentColor` 默认黑、`MiuixTheme` 不提供，
  导致 `Card` 外的 `Text` 是黑压黑；主题根部现在提供白色默认值
- 修「从榜单子页返回后回到推荐」：首页页签状态提升到 `NcmApp`
- 新增搜索热榜：`/weapi/hotsearchlist/get`，空态展示，前三名高亮，点击直接搜索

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

## v1.3.0 手表实机适配

- 按屏幕短边等比自适应（`fitScale = 短边dp / 227`，0.8~2.2），解决界面缩在屏宽 63% 的问题
- 移除 manifest 里的 `configChanges="density"`：之前系统按旧密度渲染再整屏拉伸，看着发虚
- 缩放 `LocalDensity`（dp 与 sp 同步），不是位图拉伸
- 新增边缘留白 `LocalEdgeInset`（0~24dp，默认 8）给四角 R 角让位
- 识别圆屏 / 方屏（`SCREENLAYOUT_ROUND_MASK`）
- `uses-feature watch required=false` + `supports-screens anyDensity=true`
- 封面按展示尺寸请求对应像素，不再统一 `200y200` 放大

## v1.2.0 固定签名

- 使用固定的 keystore 签名（`44:88:E5:CA…`），此后各版本可直接覆盖安装
- CI 支持从 Secrets 解码签名密钥，未配置时回退仓库内 keystore

## v1.1.0 扫码 + 后台播放

- 新增扫码登录（`qrCreate` / `qrCheck`，801/802/803 轮询）
- Media3 `MediaSessionService` 前台服务：熄屏/退出应用继续播放，出现在系统媒体控制与表盘卡片
- `setWakeMode(WAKE_MODE_NETWORK)`、音频焦点让出、拔耳机自动暂停

## v1.0.0 首个可用版本

- 登录（短信验证码走穿戴端 eapi、Cookie 粘贴）
- 首页（每日推荐 / 榜单 / 推荐歌单 / 热播）、歌单详情、搜索、播放、歌词、评论
- Rust 核心：weapi / 穿戴端 eapi 加密、Cookie 会话、JNI 单入口
