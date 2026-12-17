<p align="center">
  <img src="app/src/main/res/drawable-nodpi/secretary_icon_0.png" width="112" alt="Secretary logo">
</p>
<h1 align="center">Secretary</h1>
<p align="center">Android 个人计划工具：安排日程、专注工作、逐步实现目标。</p>
<p align="center"><a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a></p>

> 0.33.0 带来动态渐变、任务完成动效、睡眠记录和应用内闹钟。在“今天”点击闹钟图标，允许通知、精确闹钟和全屏显示，然后进行10秒闹钟测试。睡前开始记录，点击“我醒了”即可记录起床时间，进入晨间打卡和今日计划。睡眠时长根据卧床时间估算，可手动调整。

## 主要功能

- **任务与日历：** 离线创建、编辑、搜索、完成任务，支持重复任务。
- **专注计时：** 可配置的番茄钟、关联任务、专注记录和提醒。
- **自适应计划：** 根据截止日期、优先级、精力和休息需求安排任务；应用修改前需要确认。
- **目标与统计：** 追踪长期目标、活动、休息及每日状态。
- **AI 工作区：** 可选的实验性 ChatGPT 登录、对话、个人资料及可审核的任务建议。
- **Google Sheets：** 可选的身份验证双向同步、冲突审核和 CSV 导入。
- **桌面小组件：** 可滚动的今日任务列表、快捷操作。
- **外观：** 五种配色、浅色/深色/跟随系统模式、Android 12+ Material You 动态颜色及 v0.18.1 的十二种应用图标。

## 界面设计

Orbit Flow 采用圆形渐变计时器、圆角任务卡片和悬浮导航。配色与应用图标可独立选择。

<!-- SCREENSHOTS -->

## 下载及安装

打开 [GitHub Actions](https://github.com/waan271828/Secretary-/actions)，选择成功的 Build Secretary APK 运行，下载 `Secretary-release-apk`，解压并安装 `app-release.apk`。需要 Android 8.0 或更新版本。下载可能需要仓库访问权限。签名证书不变时可直接更新；卸载或更换证书前请备份数据。

## 从源码构建

需要 JDK 17、Android SDK 35 和 Gradle 8.9。

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

## 隐私与限制

核心计划数据保存在本地，可导出 JSON。计时记录及加密 AI 对话与计划备份分开保存。网络连接为可选功能；AI 仅接收用户选择的数据，任务修改须经确认。ChatGPT 登录属于实验性功能。Google Sheets 冲突需要人工审核。后台同步与提醒受 Android 权限及电池设置影响。

目前应用界面支持英语和日语；中文和俄语是文档翻译。

[版本历史](CHANGELOG.md) · [Google Sheets 配置](integration/google-apps-script/README.md) · [问题反馈](https://github.com/waan271828/Secretary-/issues)
