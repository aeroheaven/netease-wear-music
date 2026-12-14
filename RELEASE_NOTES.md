# v1.5.4 更新内容

- **修「首页歌单名不显示」**：根因是 Miuix 的 `LocalContentColor` 默认 `Color.Black`，
  而 `MiuixTheme` 不提供它，只有 `Card`/`Surface` 内部才覆盖——于是 Card 外面的 `Text`
  全是黑字压黑底。现在在主题根部提供白色默认值
- **修「进榜单子页返回后跳回推荐」**：首页页签状态从 `HomeScreen` 内部提到 `NcmApp`，
  进子页返回不再重置
- **新增搜索热榜**：搜索页空态显示热搜列表（前三名高亮），点一条直接搜；
  接口 `/weapi/hotsearchlist/get`（对照 NeteaseCloudMusicApi 的 search_hot_detail.js）
