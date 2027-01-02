<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="CurSimple">

# 课简 · CurSimple

**课表、事务、课程笔记与提醒**

课简是一款开源、免费、无广告的 Android 应用。导入学校课表，把课程、考试和个人事务排在同一张时间表里，再从备忘录和桌面小组件随时查看。

[![CI](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml) [![Stable](https://img.shields.io/badge/stable-v1.0.3-2e8b57)](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.3) [![License](https://img.shields.io/github/license/cursimple/cursimple-app)](LICENSE)

[官网](https://cursimple.github.io/?lang=zh-CN) · [下载安装](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.3) · [学校插件](https://cursimple.github.io/cursimple-plugins/) · [扩展组件](https://cursimple.github.io/cursimple-components/)

[简体中文](README.md) · [繁體中文](README_zh-TW.md) · [English](README_en.md)

</div>

## 下载安装

当前正式版为 **v1.0.3**，支持 Android 7.0 及以上。大多数手机选择 `CurSimple-arm64-v8a.apk`，无法确认架构时选择 `CurSimple-universal.apk`；发布页同时提供 `armeabi-v7a`、`x86` 和 `x86_64`。

同签名的新版本可直接覆盖安装；更换签名来源或降级前请先导出备份。完整说明与实拍配图见 [v1.0.3 更新公告](docs/release-notes/v1.0.3.md)。

<details>
<summary>关于鸿蒙（HarmonyOS NEXT）桌面小组件</summary>

原生鸿蒙的「下一节课」和「今日课表」卡片目前仅提供[源码](feature-widget/harmony/)，暂不上架。即使课简能在兼容环境中运行，Android APK 也无法添加这两张原生卡片；鸿蒙元服务需要使用 DevEco Studio 单独构建和签名，目前尚未在鸿蒙真机上验证。当前卡片需手动导入课简导出的本地 JSON 文件，课表变更后需要重新导出并导入。

支持 Android 小组件的手机可在桌面双指捏合，进入「卡片 → 全部卡片」，滑到底部的「插件」或「窗口小工具」查找课简。

</details>

## 快速开始

1. 设置学期、开学日期和作息时间，核对教学周。
2. 在「导入 / 导出课程」中选择「从教务系统导课」，搜索学校并按提示安装插件、登录与同步。没有专用插件时，可使用通用教务导入、分享码、手动添加或 AI 导入。
3. 在首次引导或「设置 → 导航布局」中选择侧边栏或内置底部导航，并在「设置 → 权限」检查通知与精确闹钟权限。桌面小组件、通知展示和后台刷新受系统及桌面设置影响。

## 核心功能

| 功能 | 说明 |
|---|---|
| 课表与事务 | 周／日视图切换，支持单双周、连堂、自选周次、考试、调课、停课与占位课。同时段多门课优先并排显示，拥挤时段支持折叠展开。个人事务按实际起止时间排列，日期旁显示当天数量。 |
| 学期、管理与统计 | 各学期独立保存课表与作息。管理列表支持列表／网格切换、独立搜索与跨列拖动排序。在「学期管理」可查看整学期或单周的课量、进度与出勤统计，并支持早八、晚课、周末筛选联动。 |
| 备忘录与分享 | 按课程或独立记录笔记，支持图片（缩略图、双指缩放）、清单、附件（Word／PDF 预览，常见 MP3／MP4 播放）、优先级、置顶、多次／重复提醒与全文搜索。支持通过课简笔记文件、分享码、二维码、长图、Word、Markdown（含图打 ZIP）和纯文本分享与导入。 |
| 提醒与闹钟 | 近期闹钟、自动规则与默认设置分组管理；上课通知、单课提醒、手动闹钟与节次规则分开配置，支持提前时间、铃声、震动与节假日例外。单课闹钟跟随实际调课，写入系统时钟后请到时钟应用核对。 |
| 桌面小组件 | 提供今日课表、下一节课、课程闹钟、迷你周／月历（含当前课时高光与只读详情预览）及可勾选待办卡片。桌面勾选支持浮窗二次确认，点击内容可打开迷你编辑器，无需进入主界面。 |
| AI 导入与课表助手 | 配置兼容服务的 URL 与 API Key 后自动获取可用模型列表。支持发送图片、文档或文字生成草稿，也可对照现有课表核对漏课与重复课程，确认预览后才写入；支持多轮对话与内置查询工具，敏感权限仍需在系统页面确认。 |
| 导入、备份与分享 | 通用教务导入支持输入学校网址；课表可导出图片（先缩略图放大预览再分享）、二维码／分享字符或 `.ics`，也可写入手机日历。支持本地 ZIP（可选类别、恢复前预览变更）和 WebDAV 备份，普通备份不含密码与令牌。 |
| 外观、导航与语言 | 支持双指缩放、自定义配色、卡片／网格／背景样式及 GIF 动态背景；内置侧边栏与底部导航随时切换。支持简体中文、繁體中文和 English，可独立设置时区。 |

## 1.0.3 主要更新

完整说明与配图见 [v1.0.3 更新公告](docs/release-notes/v1.0.3.md)。

- **桌面待办重构**：单圆圈勾选与优先级色条，勾选前浮窗二次确认；点击内容打开固定尺寸迷你编辑器，点「＋」直接添加并选择课程。
- **笔记图片与分享导入**：支持插入图片与紧凑横向工具栏；全部或单篇笔记均可通过分享码、二维码或课简笔记文件分享与预览导入，Word 与长图导出包含图片，Markdown 含图导出为 ZIP。
- **课表分享预览与闹钟重组**：课表二维码支持保存／分享与分享字符导入，图片导出先预览再分享；提醒与闹钟按近期闹钟、自动规则和默认设置重新分组。
- **占位课点选设置**：星期直接点选、时间使用选择器，周次与名称收进「更多选项」。
- **导航、统计与交互**：内置底部导航开箱即用；管理列表新增网格视图；学期管理提供课量、进度与出勤统计；支持并排重叠课程、按周修改教师／地点、跨课表复用课程信息、日期选择器滑动切月、课程详情显示上课次数，以及迷你周课表当前课时高光和只读详情。

## 界面截图

以下截图拍自 Android 模拟器，课程与笔记为演示数据。

### 1.0.3 新功能实拍

<p align="center">
  <img src="docs/release-notes/images/v1.0.3/zh-CN/desktop-todo.webp" alt="桌面待办：勾选、编辑与添加" width="460">
</p>

| 笔记分享与导入 | 课表分享先预览 | 占位课点选设置 |
|:--:|:--:|:--:|
| <img src="docs/release-notes/images/v1.0.3/zh-CN/memo-transfer.webp" alt="笔记分享与导入" width="234"> | <img src="docs/release-notes/images/v1.0.3/zh-CN/schedule-share.webp" alt="课表分享先预览" width="234"> | <img src="docs/release-notes/images/v1.0.3/zh-CN/placeholder.webp" alt="占位课点选设置" width="234"> |

### 核心界面

| 课表周视图 | 课表日视图 | 双指缩放 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-CN/week.webp" alt="课表周视图" width="234"> | <img src="docs/screenshots/zh-CN/day.webp" alt="课表日视图" width="234"> | <img src="docs/screenshots/zh-CN/zoom.webp" alt="双指缩放" width="234"> |

| 备忘录列表 | 清单与附件 | 事务管理列表 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-CN/memo.webp" alt="备忘录列表" width="234"> | <img src="docs/screenshots/zh-CN/memo-detail.webp" alt="清单与附件" width="234"> | <img src="docs/screenshots/zh-CN/library.webp" alt="事务管理列表" width="234"> |

| 今日课表小组件 | 迷你总课表 | 提醒与闹钟 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-CN/widget-today.webp" alt="今日课表小组件" width="234"> | <img src="docs/screenshots/zh-CN/widget-calendar.webp" alt="迷你总课表" width="234"> | <img src="docs/screenshots/zh-CN/reminder.webp" alt="提醒与闹钟" width="234"> |

| 插件市场 | 设置 | 课表配色 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-CN/market.webp" alt="插件市场" width="234"> | <img src="docs/screenshots/zh-CN/settings.webp" alt="设置" width="234"> | <img src="docs/screenshots/zh-CN/color-picker.webp" alt="课表配色" width="234"> |

## 学校插件与扩展组件

学校插件负责导入课表，扩展组件负责补充功能。可在应用内市场安装，也可导入各发布页中的安装包 ZIP；插件与组件各自维护独立更新日志。

| 项目 | 能力 |
|---|---|
| [长江大学教务](https://github.com/cursimple/YangtzU_course_plugin) | 导入教务课表，提供学籍、成绩、校外成绩、考试、培养计划与学分查询。 |
| [雨课堂通知](https://github.com/cursimple/YuKeTang_notice_plugin) | 同步作业、考试、课程公告和课件任务，提供提醒、日历与桌面卡片。 |
| [多平台通知](https://github.com/cursimple/cursimple-notify-component) | 按目标配置提醒转发，支持微信、QQ、飞书、企业微信、钉钉、邮箱等渠道。 |
| [布局组件](https://github.com/cursimple/cursimple-layout-component) | 可选的底栏与布局扩展组件（内置底部导航已在 v1.0.3 开箱即用）。 |

插件与组件各有独立的市场来源，支持添加其他注册表或单个仓库。私有 GitHub 仓库需填写具备对应读取权限的令牌（仅保存在本机）。安装后请在对应主页完成登录或渠道绑定。

## 常见问题

<details>
<summary>通知没弹出或闹钟没响</summary>

在「设置 → 权限」检查通知、通知渠道与精确闹钟，再核对电池优化、后台运行和勿扰模式。强制停止应用后请重新打开一次。

</details>

<details>
<summary>教务导入失败或缺课</summary>

确认登录成功并停留在正确学期的课表页，检查页面上的课程名、周次和节次是否完整，再尝试专用插件或通用导入。反馈时请注明学校、学期和应用版本，并提供脱敏信息。

</details>

<details>
<summary>笔记二维码容量不足</summary>

包含图片、附件或较长正文时，请改用课简笔记文件分享。接收方导入后先核对预览，再确认写入。

</details>

## 从源码构建

使用 JDK 17 与包含 `platforms;android-36` 的 Android SDK。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew testDebugUnitTest lintDebug
```

签名与发布流程见[开发说明](README_dev.md)，版本号在 `gradle.properties` 中维护。编写学校插件或扩展组件请阅读[插件开发指南](docs/plugin-system.md)。

## 反馈与参与

- [提交问题](https://github.com/cursimple/cursimple-app/issues)
- [使用交流](https://github.com/cursimple/cursimple-app/discussions)
- [贡献学校插件](https://github.com/cursimple/cursimple-plugins)
- [贡献扩展组件](https://github.com/cursimple/cursimple-components#contribute)

## 开源许可

[MIT License](LICENSE) · Copyright © 2026 CurSimple
