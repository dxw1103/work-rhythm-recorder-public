# 作息记录器

一个基于 Android 使用事件推算起床和入睡时间的极简 App。

## 当前范围：MVP 第四阶段

- Jetpack Compose 首页与设置页
- `PACKAGE_USAGE_STATS` 使用情况访问权限检测
- 跳转系统使用情况访问设置页
- Notion Token 与 Database ID 输入框占位
- 读取最近 24 小时的前台使用事件
- 显示事件总数和最新 20 条事件
- 未授权、空数据和异常状态提示
- 估算昨晚睡觉时间、今天起床时间和睡眠时长
- 显示可信度、计算依据和数据不足提示
- 在本机保存 Notion Integration Token 和 Database ID
- 手动新建或更新当日 Notion 作息记录
- 同步前校验现有数据库的四个字段，不自动新增或修改字段

本阶段仅支持手动同步，不使用 WorkManager 或自动后台同步。

## 隐私与配置

公开源码不包含任何 Notion Token、Database ID 或设备配置。请在 App 设置页填写自己的 Notion Integration Token、作息数据库 ID，以及可选的日常随记数据库 ID。Token 只保存在设备本地，不应提交到 Git 仓库。

## 运行

1. 用 Android Studio 打开本目录。
2. 等待 Gradle Sync 完成（需 JDK 17 和 Android SDK 35）。
3. 连接 Android 8.0 或更高版本的手机，开启 USB 调试。
4. 选择 `app` 运行配置，点击 Run。
5. 在 App 首页点击「前往开启权限」，在系统页面开启「作息记录器」。

## Notion 手动同步

1. 在 Notion 中将现有的「我的作息时间」数据库连接给 Integration。
2. 在 App 设置页填写 Integration Token 和 Database ID，点击保存。
3. 回到首页先点击「计算今日作息」，再点击「同步到 Notion」。

同步只使用 `Name`、`起床时间`、`睡觉时间`、`睡眠时间(时)` 四个现有字段。重复同步同一日期会更新原记录。
