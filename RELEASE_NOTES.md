# v1.9.7 更新内容

你说滑动还有些许卡顿 —— 这版按你的建议**手搓了一套自己的 Miuix**，同时把滑动路径上
剩下几处「看不见的每帧开销」也一并掐掉了。

## 1. 手搓 mini 组件层（替换 Miuix 的 5 个高频组件）

新增 `ui/mini/Mini.kt`：`Text` / `Icon` / `Card` / `IconButton` / `InfiniteProgressIndicator`，
同名同默认值，只改 import 就切换。现在 Miuix 只剩输入类（`TextField` / `Slider` / `Switch` /
`Button` / `TextButton`）——它们不在滚动路径上，手写只会添焦点、键盘、拖拽阈值的新 bug，换不来一帧。

为什么这几个值得手搓（对着 0.8.8 源码数出来的）：

| Miuix 组件 | 每个节点附赠的东西 | mini 版 |
|---|---|---|
| `Text` | 每次重组 `style.merge(...)` 新建一个 TextStyle，还要先读 `LocalTextStyles` + `LocalContentColor` | 样式对象按参数缓存，零 CompositionLocal |
| `Card` | `MutableInteractionSource` + 2×`rememberUpdatedState` + `semantics{isTraversalGroup}` + `combinedClickable` 的三个手势检测器 | 只剩 `clip` + `background` + 一个 `clickable` |
| `IconButton` | 自带 interactionSource 并订阅按压状态流 | `Box` + `clickable`，点击区照旧 |
| `InfiniteProgressIndicator` | 多组动画状态 | 一段 `Canvas` 弧，只走绘制阶段 |

一屏列表大概 30 行 × 2 段文字 = **60 次对象分配/帧** 直接归零，GC 抖动就是那些「不知为何掉的一帧」。

## 2. 播放页：进度刷新不再拖着整屏重组

以前 `NowPlayingScreen` 在顶层订阅进度，**每 200ms 重组一次整个三段式容器**（pager、页签、当前页全部内容）。
现在：

- 播放页自己订阅（200ms，进度条要平滑）
- **歌词页量化到 500ms** 才写状态（整页重组从每秒 5 次降到 2 次）——歌词只需要知道「现在第几句」，不需要 200ms 精度
- **手指正在翻歌词时完全不刷新进度**，也不会再被 `animateScrollToItem` 拽回当前句

最后一条是歌词页滑动发涩的直接原因：自动滚动动画和手势在抢同一个滚动状态。

## 3. 滑动时不再和迷你播放条抢帧

底部迷你条常驻在首页 / 歌曲列表 / 搜索结果 / 歌单页，以前每 200ms 写一次进度 → 一滑列表就是十几帧都在「你的滑动」和「它的重组」之间排。现在**任何列表滚动期间迷你条冻结进度**，松手立刻恢复（误差最多 0.3 秒）。

## 4. 图片这一侧的两个隐性开销

- **图片节点不再订阅全局滚动状态**：以前每个 `RemoteImage` 都在组合里读 `scrollingNow.value`，于是「开始滑」和「停下来」各触发一次**整屏图片节点重组**——恰好在最不该分配的两个瞬间。改成在协程里等滚动停下，组合层零订阅。
- **贴图串行放行**：位图写进组合 + 首次绘制的纹理上传如果十几张挤在同一帧，就是停手那一下的顿挫。现在用一道闸每 ~28ms 只贴一张，观感变成图片依次浮现。

## 5. 没有动的地方

- 主题色、字号、行高**完全保持原样**：`mini.Text` 的默认字号 14sp / 行高 18sp 就是原 Miuix `main` 样式的值，改默认值会让整屏布局错位
- `MiuixTheme` 仍然在最外层，`TextField` / `Slider` / `Switch` 走它，所以输入界面和以前一模一样

---

## 如果还有卡顿，请告诉我是哪一页

现在剩下的成本基本都在「文本测量」和「LazyColumn 布局」本身，这类要靠**减少同一屏的节点数**（比如列表每屏少几行、歌词关掉译文）来换，我需要知道具体是哪一页：

首页 / 歌曲列表 / 歌单封面列表 / 搜索结果 / 评论 / 歌词 / 播放页左右滑 —— 哪个还涩，滑的时候是「起步顿」还是「停手顿」。

> 本 App 全部代码由 AI 编写，不适合当作学习参考。
