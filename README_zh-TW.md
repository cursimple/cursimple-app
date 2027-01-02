<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="CurSimple">

# 課簡 · CurSimple

**課表、行程、課程筆記與提醒**

課簡是一款開源、免費、無廣告的 Android 應用程式。匯入學校課表，把課程、考試和個人行程排在同一張時間表裡，再從備忘錄和桌面小工具隨時查看。

[![CI](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml) [![Stable](https://img.shields.io/badge/stable-v1.0.3-2e8b57)](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.3) [![License](https://img.shields.io/github/license/cursimple/cursimple-app)](LICENSE)

[官網](https://cursimple.github.io/?lang=zh-TW) · [下載安裝](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.3) · [學校外掛](https://cursimple.github.io/cursimple-plugins/) · [擴充元件](https://cursimple.github.io/cursimple-components/)

[简体中文](README.md) · [繁體中文](README_zh-TW.md) · [English](README_en.md)

</div>

## 下載安裝

目前正式版為 **v1.0.3**，支援 Android 7.0 及以上。大多數手機請選 `CurSimple-arm64-v8a.apk`，無法確認架構時可選 `CurSimple-universal.apk`；發布頁另提供 `armeabi-v7a`、`x86` 與 `x86_64`。

簽章相同的新版本可直接覆蓋安裝；更換簽章來源或降級前請先匯出備份。完整說明與實拍圖片請見 [v1.0.3 更新公告](docs/release-notes/v1.0.3.zh-TW.md)。

<details>
<summary>關於 HarmonyOS（HarmonyOS NEXT）桌面小工具</summary>

原生 HarmonyOS 的「下一節課」和「今日課表」卡片目前僅提供[原始碼](feature-widget/harmony/)，暫不上架。即使課簡能在相容環境中執行，Android APK 也無法加入這兩張原生卡片；鴻蒙元服務需要使用 DevEco Studio 另外建置與簽章，目前尚未在鴻蒙實機驗證。目前卡片需手動匯入課簡匯出的本機 JSON 檔案，課表變更後需重新匯出並匯入。

支援 Android 小工具的手機可在桌面雙指捏合，進入「卡片 → 全部卡片」，滑到底部的「外掛」或「視窗小工具」尋找課簡。

</details>

## 快速開始

1. 設定學期、開學日期和作息時間，核對教學週。
2. 在「匯入 / 匯出課程」選擇「從教務系統匯入課表」，搜尋學校並依提示安裝外掛、登入及同步。找不到專用外掛時，可試通用教務匯入、分享碼、手動加入或 AI 匯入。
3. 在首次引導或「設定 → 導覽配置」選擇側邊欄或內建底部導覽，並在「設定 → 權限」檢查通知與精確鬧鐘權限。桌面小工具、通知呈現與背景更新會受系統及桌面設定影響。

## 核心功能

| 功能 | 說明 |
|---|---|
| 課表與行程 | 週／日檢視切換，支援單雙週、連堂、自選週次、考試、調課、停課與占位課。同時段多門課優先並排顯示，擁擠時段支援摺疊展開。個人行程依實際起訖時間排列，日期旁顯示當天數量。 |
| 學期、管理與統計 | 各學期獨立保存課表與作息。管理清單支援清單／網格切換、獨立搜尋與跨欄拖曳排序。在「學期管理」可查看整學期或單週的課量、進度與出勤統計，並支援早八、晚課與週末篩選聯動。 |
| 備忘錄與分享 | 依課程或獨立記錄筆記，支援圖片（縮圖、雙指縮放）、清單、附件（Word／PDF 預覽，常見 MP3／MP4 播放）、優先級、置頂、多次／重複提醒與全文搜尋。支援透過課簡筆記檔案、分享碼、QR 碼、長圖、Word、Markdown（含圖打 ZIP）和純文字分享與匯入。 |
| 提醒與鬧鐘 | 近期鬧鐘、自動規則與預設設定分組管理；上課通知、單課提醒、手動鬧鐘與節次規則分開設定，支援提前時間、鈴聲、震動與假日例外。單課鬧鐘跟隨實際調課，寫入系統時鐘後請到時鐘應用程式核對。 |
| 桌面小工具 | 提供今日課表、下一堂課、課程鬧鐘、迷你週曆／月曆（含目前課時高光與唯讀詳情預覽）及可勾選待辦卡片。桌面勾選支援浮窗二次確認，點內容可開啟迷你編輯器，無需進入主畫面。 |
| AI 匯入與課表助理 | 設定相容服務的網址與 API 金鑰後自動擷取可用模型清單。支援傳送圖片、文件或文字產生草稿，也可對照現有課表核對漏課與重複課程，確認預覽後才寫入；支援多輪對話與內建查詢工具，敏感權限仍須在系統頁面確認。 |
| 匯入、備份與分享 | 通用教務匯入支援輸入學校網址；課表可匯出圖片（先縮圖放大預覽再分享）、QR 碼／分享字元或 `.ics`，也可寫入手機行事曆。支援本機 ZIP（可選類別、還原前預覽變更）和 WebDAV 備份，一般備份不含密碼與權杖。 |
| 外觀、導覽與語言 | 支援雙指縮放、自訂配色、卡片／網格／背景樣式及 GIF 動態背景；內建側邊欄與底部導覽隨時切換。支援簡體中文、繁體中文和 English，可獨立設定時區。 |

## 1.0.3 主要更新

完整說明與配圖請見 [v1.0.3 更新公告](docs/release-notes/v1.0.3.zh-TW.md)。

- **桌面待辦重構**：單圓圈勾選與優先順序色條，勾選前浮窗二次確認；點內容開啟固定尺寸迷你編輯器，點「＋」直接新增並選擇課程。
- **筆記圖片與分享匯入**：支援插入圖片與緊湊橫向工具列；全部或單篇筆記皆可透過分享碼、QR 碼或課簡筆記檔案分享與預覽匯入，Word 與長圖匯出包含圖片，Markdown 含圖匯出為 ZIP。
- **課表分享預覽與鬧鐘重組**：課表 QR 碼支援儲存／分享與分享字元匯入，圖片匯出先預覽再分享；提醒與鬧鐘依近期鬧鐘、自動規則與預設設定重新分組。
- **占位課點選設定**：星期直接點選、時間使用選擇器，週次與名稱收進「更多選項」。
- **導覽、統計與互動**：內建底部導覽開箱即用；管理清單新增網格檢視；學期管理提供課量、進度與出勤統計；支援並排重疊課程、依週修改教師／地點、跨課表重用課程資訊、日期選擇器滑動切月、課程詳情顯示上課次數，以及迷你週課表目前課時高光與唯讀詳情。

## 介面截圖

以下截圖拍自 Android 模擬器，課程與筆記為示範資料。

### 1.0.3 新功能實拍

<p align="center">
  <img src="docs/release-notes/images/v1.0.3/zh-TW/desktop-todo.webp" alt="桌面待辦：勾選、編輯與新增" width="460">
</p>

| 筆記分享與匯入 | 課表分享先預覽 | 占位課點選設定 |
|:--:|:--:|:--:|
| <img src="docs/release-notes/images/v1.0.3/zh-TW/memo-transfer.webp" alt="筆記分享與匯入" width="234"> | <img src="docs/release-notes/images/v1.0.3/zh-TW/schedule-share.webp" alt="課表分享先預覽" width="234"> | <img src="docs/release-notes/images/v1.0.3/zh-TW/placeholder.webp" alt="占位課點選設定" width="234"> |

### 核心介面

| 課表週檢視 | 課表日檢視 | 雙指縮放 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-TW/week.webp" alt="課表週檢視" width="234"> | <img src="docs/screenshots/zh-TW/day.webp" alt="課表日檢視" width="234"> | <img src="docs/screenshots/zh-TW/zoom.webp" alt="雙指縮放" width="234"> |

| 備忘錄清單 | 清單與附件 | 行程管理清單 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-TW/memo.webp" alt="備忘錄清單" width="234"> | <img src="docs/screenshots/zh-TW/memo-detail.webp" alt="清單與附件" width="234"> | <img src="docs/screenshots/zh-TW/library.webp" alt="行程管理清單" width="234"> |

| 今日課表小工具 | 迷你總課表 | 提醒與鬧鐘 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-TW/widget-today.webp" alt="今日課表小工具" width="234"> | <img src="docs/screenshots/zh-TW/widget-calendar.webp" alt="迷你總課表" width="234"> | <img src="docs/screenshots/zh-TW/reminder.webp" alt="提醒與鬧鐘" width="234"> |

| 外掛市集 | 設定 | 課表配色 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-TW/market.webp" alt="外掛市集" width="234"> | <img src="docs/screenshots/zh-TW/settings.webp" alt="設定" width="234"> | <img src="docs/screenshots/zh-TW/color-picker.webp" alt="課表配色" width="234"> |

## 學校外掛與擴充元件

學校外掛負責匯入課表，擴充元件提供進階功能。可在應用程式市集安裝，也可匯入各發布頁中的安裝包 ZIP；外掛與元件各自維護獨立更新紀錄。

| 項目 | 功能 |
|---|---|
| [長江大學教務](https://github.com/cursimple/YangtzU_course_plugin) | 匯入教務課表，提供學籍、成績、校外成績、考試、培養計畫與學分查詢。 |
| [雨課堂通知](https://github.com/cursimple/YuKeTang_notice_plugin) | 同步作業、考試、課程公告及課件任務，提供提醒、行事曆與桌面卡片。 |
| [多平台通知](https://github.com/cursimple/cursimple-notify-component) | 依接收目標設定提醒轉送，支援微信、QQ、飛書、企業微信、釘釘、電郵等管道。 |
| [版面元件](https://github.com/cursimple/cursimple-layout-component) | 選用的底欄與版面擴充元件（內建底部導覽已在 v1.0.3 開箱即用）。 |

外掛與擴充元件各自管理市場來源，支援新增其他註冊表或個別儲存庫。私人 GitHub 儲存庫需使用具備對應讀取權限的權杖（僅保存在本機）。安裝後請在對應首頁登入或綁定通知管道。

## 常見問題

<details>
<summary>通知沒有跳出或鬧鐘沒響</summary>

在「設定 → 權限」檢查通知、通知管道與精確鬧鐘，再確認省電限制、背景執行與勿擾模式。強制停止應用程式後請重新開啟一次。

</details>

<details>
<summary>教務匯入失敗或缺課</summary>

確認登入成功並停留在正確學期的課表頁，檢查課名、週次與節次是否齊全，再試專用外掛或通用匯入。回報時請附上學校、學期、版本與去識別化資訊。

</details>

<details>
<summary>筆記 QR 碼容量不足</summary>

包含圖片、附件或較長內文時，請改用課簡筆記檔案分享。接收方可先預覽，再確認匯入。

</details>

## 從原始碼建置

使用 JDK 17 與包含 `platforms;android-36` 的 Android SDK。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew testDebugUnitTest lintDebug
```

簽章與發布流程請參考[開發說明](README_dev.md)，版本號在 `gradle.properties` 維護。開發學校外掛或擴充元件請閱讀[外掛開發指南](docs/plugin-system.md)。

## 回報與參與

- [提交問題](https://github.com/cursimple/cursimple-app/issues)
- [使用交流](https://github.com/cursimple/cursimple-app/discussions)
- [貢獻學校外掛](https://github.com/cursimple/cursimple-plugins)
- [貢獻擴充元件](https://github.com/cursimple/cursimple-components#contribute)

## 開源授權

[MIT License](LICENSE) · Copyright © 2026 CurSimple
