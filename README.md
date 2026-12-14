<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" width="96" alt="CurSimple">

# 课简 · CurSimple

**课表、事务、课程笔记与提醒**

课简是一款开源、免费、无广告的 Android 应用。导入学校课表，把课程、考试和个人事务排在同一张时间表里，再从备忘录和桌面小组件随时查看。

[![CI](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml) [![Stable](https://img.shields.io/badge/stable-v1.0.1-2e8b57)](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.1) [![License](https://img.shields.io/github/license/cursimple/cursimple-app)](LICENSE)

[官网](https://cursimple.github.io/?lang=zh-CN) · [下载安装](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.1) · [学校插件](https://cursimple.github.io/cursimple-plugins/) · [扩展组件](https://cursimple.github.io/cursimple-components/)

[简体中文](README.md) · [繁體中文](README_zh-TW.md) · [English](README_en.md)

</div>

## 下载安装

当前正式版为 **v1.0.2**，支持 Android 7.0 及以上。大多数手机选择 `CurSimple-arm64-v8a.apk`。无法确认架构时选择 `CurSimple-universal.apk`。发布页也提供 `armeabi-v7a`、`x86` 和 `x86_64`。同签名的新版本可覆盖安装，换签名或降级前先导出备份。查看[更新公告与实拍截图](docs/release-notes/v1.0.2.md)。

### AI 导入与课表助手

在「导入 / 导出课程」里打开「AI 导入」。配置自己的兼容服务后，填好 URL 和 API Key 就会获取该 Key 可用的模型列表。你可以发图片、文档或直接描述课程。AI 会先给出草稿，也可以拿一份完整课表核对漏课和重复课程，确认预览后才写入。查询课表可以使用内置工具，敏感权限仍要自己在系统页面确认。

### 鸿蒙桌面小组件

纯血鸿蒙（HarmonyOS NEXT）的「下一节课」和「今日课表」原生卡片目前仅提供[源码](feature-widget/harmony/)，暂不上架。即使课简能在兼容环境里运行，Android APK 也无法添加这两张原生卡片。鸿蒙元服务需要用 DevEco Studio 单独构建和签名，目前还没在鸿蒙真机上验证。

当前卡片需要手动导入课简导出的本地 JSON 文件。课表变更后，需要重新导出并导入。

如果手机支持 Android 小组件，可以在桌面双指捏合，进入「卡片 → 全部卡片」，滑到最下方的「插件」查找课简。部分版本显示为「窗口小工具」。

## 开始使用

1. 设置学期、开学日期和作息，核对教学周。
2. 在课表中选择「从教务系统导课」，搜索学校并按提示安装插件、登录和同步。如果找不到专用插件，尝试通用教务导入、分享码、手动添加或 AI 导入。
3. 在设置中检查系统通知和精确闹钟权限。桌面小组件、通知展示和后台刷新受系统及桌面设置影响。

## 功能

| 功能 | 操作与适用场景 |
|---|---|
| 课表与事务 | 按周或按天查看。课程支持单双周、连堂、自选周次、考试与调课。组会等事务按实际起止时间排列，日期旁显示当天事务数量。 |
| 学期与课程管理 | 学期分别保存课表和作息。可复用已有课程的名称、教师与地点，也可按周设置不同教师或地点。 |
| 备忘录 | 按课程或独立记录笔记，支持图片、清单、优先级、置顶和全文搜索。可分享单篇或多篇笔记，使用文件、二维码、分享码、长图、Word、Markdown 或纯文本。 |
| 提醒与闹钟 | 上课通知、单课提醒、手动闹钟与节次规则分别设置。可调整提前时间、铃声、震动及节假日例外。写入系统时钟后，到时钟应用核对。 |
| 桌面小组件 | 可查看今日课表、下一节课、课程闹钟和周／月历，也可在桌面勾选待办。提供桌面卡片的扩展组件启用后可按需添加。 |
| 备份与分享 | 支持本地 ZIP 和 WebDAV 备份、课表图片、二维码及 `.ics` 导出。备份恢复前可预览变更，普通备份不包含账号密码和令牌。 |
| 外观与语言 | 双指缩放课表，调整颜色、卡片、网格和背景。应用支持简体中文、繁體中文和 English，可独立设置时区。 |

### 教务导入和备份

- 通用教务导入支持输入学校网址。登录后进入本学期的课表页，再点击「上传课表」。解析失败时会说明缺少的内容，原课表可以继续使用。
- 课表可导出图片、二维码或 `.ics`，也可写入手机日历。图文笔记内容较多时，优先用课简笔记文件分享。含图片的 Markdown 会打包为 ZIP。
- 本地备份可选数据类别。恢复前先看新增、修改和删除摘要，再确认应用到当前设备。

## 1.0.1 新功能

[查看完整更新公告与配图](docs/release-notes/v1.0.1.md)。

- 按多个日期添加课程并分别设置节次，可复制课程和考试到新日期。
- 备忘录在同一条笔记中添加多次提醒，支持指定日期和每日、每周、每月重复。Word、PDF 可在应用内预览，常见 MP3、MP4 可播放，Excel 和 PPT 提供文件名、格式和大小并交给其他应用打开。
- 今日课表小组件默认 4×2，迷你总课表默认 4×5。课表可使用 GIF 动态背景，小组件背景独立配置。发现更新时默认显示红点，也可在「关于」开启弹窗。

## 界面截图

截图拍自安卓模拟器，使用示例课程和笔记。每份 README 使用对应语言的应用界面。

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

学校插件负责导入课表，独立组件负责扩展功能。可在应用市场安装，也可导入发布页中的 ZIP。可用功能和最低版本以各包的说明为准。

| 项目 | 能力 |
|---|---|
| [长江大学教务](https://github.com/cursimple/YangtzU_course_plugin) | 导入教务课表，提供成绩、学籍、培养计划和学分等查询入口。 |
| [雨课堂通知](https://github.com/cursimple/YuKeTang_notice_plugin) | 同步作业、考试、课程公告和课件任务，并提供提醒、日历与桌面卡片。 |
| [多平台通知](https://github.com/cursimple/cursimple-notify-component) | 按目标配置提醒转发，支持微信、QQ、飞书、企业微信、钉钉、邮箱等渠道。 |

插件与组件各有独立的市场来源。可添加其他注册表或单个仓库。私有 GitHub 仓库使用具备相应读取权限的令牌，保存在本机。组件安装后在自己的主页完成登录或通知渠道绑定。

## 常见问题

<details>
<summary>通知没弹出或闹钟没响</summary>

在「设置 → 权限」检查通知、通知渠道和精确闹钟，再检查电池限制、后台运行和勿扰模式。强制停止应用后请重新打开。

</details>

<details>
<summary>教务导入失败或缺课</summary>

确认登录成功并进入正确学期的课表页。检查课程名、周次和节次是否齐全，再尝试专用插件或通用导入。反馈时注明学校、学期和应用版本，提供脱敏信息。

</details>

<details>
<summary>笔记二维码容量不足</summary>

包含图片、附件或大量文字时，选择课简笔记文件。接收方导入后先核对预览，再确认归档。

</details>

## 从源码构建

使用 JDK 17 和包含 `platforms;android-36` 的 Android SDK。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew testDebugUnitTest lintDebug
```

签名与发布流程见[开发说明](README_dev.md)。版本在 `gradle.properties` 中维护。编写学校插件或扩展组件请阅读[插件开发指南](docs/plugin-system.md)。

## 反馈与参与

- [提交问题](https://github.com/cursimple/cursimple-app/issues)
- [使用交流](https://github.com/cursimple/cursimple-app/discussions)
- [贡献学校插件](https://github.com/cursimple/cursimple-plugins)
- [贡献扩展组件](https://github.com/cursimple/cursimple-components#contribute)

## 开源许可

[MIT License](LICENSE) · Copyright © 2026 CurSimple
