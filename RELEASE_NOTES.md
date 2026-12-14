# v1.5.3 更新内容

- **不再跟随系统日间夜间**：主题父类从 `Theme.DeviceDefault` 改为 `Theme.Material.NoActionBar`，
  并关闭 `forceDarkAllowed`，只保留一套暗色
- **修「文字莫名其妙消失」**：Miuix 暗色默认值里 `onSurfaceContainerHigh = #666666`、
  `onSecondaryContainer = #7C7C7C`、`onSurfaceContainerVariant = #737373`，
  配近黑容器等于深灰压深灰。现在把 `on*` 全部显式设为白色系
- 正文统一黑底白字；次要说明文字用 `#9A9AA2`（对纯黑约 6.7:1）
- 评论区用户名用淡蓝 `#7FB6FF` 区分，正文纯白
