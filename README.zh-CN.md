<p align="center">
  <img src="app/src/main/res/drawable-nodpi/secretary_icon_1.png" width="88" alt="Secretary logo">
</p>
<h1 align="center">Secretary</h1>
<p align="center">安排每天的计划，专注完成一项任务，回顾一周的进展。核心功能支持离线使用。</p>
<p align="center"><a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a></p>

<p align="center"><strong><a href="https://github.com/waan271828/Secretary-/releases/latest">下载 APK</a></strong> · Android 8.0+</p>

<p align="center">
  <img src="docs/screens/today.png" width="23%" alt="深色模式下的今日任务">
  <img src="docs/screens/calendar.png" width="23%" alt="日历">
  <img src="docs/screens/ambient.png" width="23%" alt="全屏休息计时器">
  <img src="docs/screens/appearance-sunrise.png" width="23%" alt="配色选择">
</p>

## 睡眠与闹钟

在“今天”点击闹钟图标，允许通知、精确闹钟和全屏显示，然后进行10秒闹钟测试。睡前开始记录，点击“我醒了”即可记录起床时间，进入晨间打卡和今日计划。睡眠时长根据卧床时间估算，可手动调整。

## 主要功能

- **任务与日历：** 离线创建、编辑、搜索、完成任务，支持重复任务。
- **专注计时：** 可配置的番茄钟、关联任务、专注记录和提醒。
- **自适应计划：** 根据截止日期、优先级、精力和休息需求安排任务；应用修改前需要确认。
- **目标与统计：** 追踪长期目标、活动、休息及每日状态。
- **AI 工作区：** 可选的实验性 ChatGPT 登录、对话、个人资料及可审核的任务建议。
- **Google Sheets：** 可选的身份验证双向同步、冲突审核和 CSV 导入。
- **桌面小组件：** 可滚动的今日任务列表、快捷操作。
- **外观：** 九种配色、浅色和深色模式、跟随系统、Android 12 及以上的壁纸动态取色和十二种应用图标。

## 界面设计

可在番茄钟与秒表之间切换。全屏时钟遵循系统的屏幕旋转设置。配色和应用图标可独立选择。

## 下载及安装

在[最新版本](https://github.com/waan271828/Secretary-/releases/latest)的 **Assets** 中下载 **.apk** 文件，在 Android 8.0 或更高版本的设备上打开。更新前请将 JSON 备份保存到应用之外，再覆盖安装。如果签名不匹配，请先确认备份可用，暂时保留原应用。

## 从源码构建

需要 JDK 17、Android SDK 35 和 Gradle 8.9。

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

## 隐私与限制

核心功能无需登录。JSON 备份未加密，请妥善保存。AI 会收到你选择的数据，默认在修改任务之前请求确认。ChatGPT 登录为实验性功能。Google 表格同步可选。请确认闹钟权限并提前测试。

界面支持简体中文、繁体中文、英语、日语、俄语、西班牙语、法语和葡萄牙语。部分内容仍以英文显示。

[版本历史](CHANGELOG.md) · [Google Sheets 配置](integration/google-apps-script/README.md) · [问题反馈](https://github.com/waan271828/Secretary-/issues)
