# v1.9.13 更新内容

上一版（v1.9.12）已经把手表侧的调试通道建起来了，这一版把它从「只能看状态」变成
**「我能自己查问题」**。前提没变：手表和手机在同一个局域网。

## 调试服务现在有四个入口

打开 **我的 → 关于 → 连点版本号 5 次 → 开发者模式 → HTTP 调试服务**，页面会显示形如
`http://192.168.0.x:8777` 的地址，把那个 IP 发我就行（不用扫描，不用你找端口）：

| 路径 | 作用 |
|---|---|
| `/ping` | 探活，返回版本号与运行时长 |
| `/status` | 实时 JSON：播放器状态、接口耗时、帧率、登录态摘要、切页栈 |
| `/logs?grep=net&limit=200` | 纯文本日志，可按标签（`net` / `img` / `nav` / `key` / `dev`）过滤 |
| `/call?method=recommendSongs&args={"limit":3}` | **远程调用 Rust 核心接口，返回原始 JSON** |

## `/call` 是这一版的关键

以前判断接口对不对，只能靠你在表上截图、我猜字段。现在我自己 curl 一次就能看到网易返回的
原始结构——比如红心列表到底给了 `ids` 还是 `songs`、是不是被风控 `-462`、某个歌单为什么空。

安全上做了两层约束：

- **递归脱敏**：返回里出现 `token` / `cookie` / `password` / `pwd` / `mobile` / `phone` 一律替换成 `***`
- **禁区**：`fetchBytes`（能抓任意 URL，等于把表变成通用代理）、`getCookie` / `setCookie`、
  `login` / `loginCaptcha` / `sendCaptcha`、`init` / `logout` 全部拒绝调用

另外响应加了 `Access-Control-Allow-Origin: *`，你在手机浏览器里开个页面也能直接轮询。

## 注意

调试服务是**手动开启、默认关闭**的；开着的时候局域网内任何设备都能读这些接口，
所以在公共 WiFi（咖啡厅、公司网络）下别开，用完关掉。

## 下载

签名与之前所有版本一致，**直接覆盖安装**：

```
https://github.com/aeroheaven/netease-wear-music/releases/download/v1.9.13/netease-wear-music-1.9.13-debug.apk
```

慢就加前缀 `https://gh-proxy.org/`。

> 本 App 全部代码由 AI 编写，不适合当作学习参考。
