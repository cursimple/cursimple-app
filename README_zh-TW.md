<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" width="96" alt="CurSimple">

# 課簡 · CurSimple

**課表、行程、課程筆記與提醒**

課簡是一款開源、免費、無廣告的 Android 應用程式。匯入學校課表，把課程、考試和個人行程排在同一張時間表裡，再從備忘錄和桌面小工具隨時查看。

[![CI](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/cursimple/cursimple-app/actions/workflows/android-ci.yml) [![Stable](https://img.shields.io/badge/stable-v1.0.1-2e8b57)](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.1) [![License](https://img.shields.io/github/license/cursimple/cursimple-app)](LICENSE)

[官網](https://cursimple.github.io/?lang=zh-TW) · [下載安裝](https://github.com/cursimple/cursimple-app/releases/tag/v1.0.1) · [學校外掛](https://cursimple.github.io/cursimple-plugins/) · [擴充元件](https://cursimple.github.io/cursimple-components/)

[简体中文](README.md) · [繁體中文](README_zh-TW.md) · [English](README_en.md)

</div>

## 下載安裝

目前正式版是 **v1.0.2**，支援 Android 7.0 以上。大多數手機請選 `CurSimple-arm64-v8a.apk`。無法確認架構時可選 `CurSimple-universal.apk`。發布頁另提供 `armeabi-v7a`、`x86` 和 `x86_64`。簽章相同時可直接安裝新版本，換簽章或降級前請先匯出備份。查看[更新公告與介面截圖](docs/release-notes/v1.0.2.zh-TW.md)。

### AI 匯入與課表助理

在「匯入 / 匯出課程」開啟「AI 匯入」，填好相容服務的網址與 API 金鑰，課簡會擷取該金鑰可用的模型。可傳送圖片、支援的文件或文字。先檢視草稿，也可用完整課表核對漏課與重複課程，確認後才儲存。受指示時，助理可透過內建工具查詢課表；敏感權限仍須自行在系統設定確認。

### HarmonyOS 桌面小工具

原生 HarmonyOS（HarmonyOS NEXT）的「下一節課」和「今日課表」卡片目前僅提供[原始碼](feature-widget/harmony/)，暫不上架。即使課簡能在相容環境執行，Android APK 也無法加入這兩張原生卡片。鴻蒙元服務需要使用 DevEco Studio 另外建置及簽章，目前還沒在鴻蒙實機上驗證。

目前卡片需要手動匯入課簡匯出的本機 JSON 檔案。課表變更後，需要重新匯出並匯入。

若手機支援 Android 小工具，在桌面雙指捏合，進入「卡片 → 全部卡片」，滑到底部的「外掛」尋找課簡。部分版本稱為「視窗小工具」。

## 開始使用

1. 設定學期、開學日期和作息，核對教學週。
2. 在課表選擇「從教務系統匯入課表」，搜尋學校並依提示安裝外掛、登入及同步。找不到專用外掛時，可試通用教務匯入、分享碼、手動加入或 AI 匯入。
3. 在設定檢查系統通知和精確鬧鐘權限。桌面小工具、通知呈現與背景更新都會受系統及桌面設定影響。

## 功能

| 功能 | 操作與適用情境 |
|---|---|
| 課表與行程 | 依週或日查看。課程支援單雙週、連堂、自選週次、考試與調課。小組會議等行程依實際起訖時間排列，日期旁顯示當天行程數量。 |
| 學期與課程管理 | 各學期分開保存課表和作息。可沿用現有課程的名稱、教師與地點，也可依週設定不同的教師或地點。 |
| 備忘錄 | 依課程整理或單獨記錄筆記，支援圖片、清單、優先級、置頂及全文搜尋。可透過檔案、QR Code、分享碼、長圖、Word、Markdown 或純文字分享單篇或多篇筆記。 |
| 提醒與鬧鐘 | 分開設定上課通知、單課提醒、手動鬧鐘與節次規則。可調整提前時間、鈴聲、震動及假日例外。寫入系統時鐘後，請到時鐘應用程式核對。 |
| 桌面小工具 | 可查看今日課表、下一堂課、課程鬧鐘與週曆／月曆，也能在桌面勾選待辦。提供桌面卡片的擴充元件啟用後可按需加入。 |
| 備份與分享 | 支援本機 ZIP 與 WebDAV 備份、課表圖片、QR Code 和 `.ics` 匯出。還原前可預覽變更，一般備份不包含帳號密碼及權杖。 |
| 外觀與語言 | 雙指縮放課表，調整顏色、卡片、格線和背景。應用程式支援簡體中文、繁體中文和 English，可獨立設定時區。 |

### 教務匯入與備份

- 通用教務匯入可輸入學校網址。登入後進入本學期的課表頁面，再點選「上傳課表」。解析失敗時會說明缺少的資料，原有課表可繼續使用。
- 課表可匯出圖片、QR Code 或 `.ics`，也可寫入手機行事曆。圖文筆記內容較多時，可使用課簡筆記檔案分享。含圖片的 Markdown 會打包成 ZIP。
- 本機備份可選擇資料類別。還原前先查看新增、修改與刪除的摘要，再確認套用到目前裝置。

## 1.0.1 新功能

[查看完整更新公告與圖片](docs/release-notes/v1.0.1.zh-TW.md)。

- 依多個日期新增課程並分別設定節次，也可將課程與考試複製到新日期。
- 在同一則筆記加入多次提醒，可指定日期或每日、每週、每月重複。Word、PDF 可在應用程式內預覽，常見 MP3、MP4 可播放，Excel 與 PPT 可查看檔名、格式、大小並交給其他應用程式開啟。
- 今日課表小工具預設 4×2，迷你總課表預設 4×5。課表可使用 GIF 動態背景，小工具背景另外設定。更新預設顯示紅點，可在「關於」開啟彈出視窗。

## 介面截圖

截圖拍自 Android 模擬器，使用示範課表與筆記。每份 README 使用對應語言的應用程式介面。

| 課表週視圖 | 課表日視圖 | 雙指縮放 |
|:--:|:--:|:--:|
| <img src="docs/screenshots/zh-TW/week.webp" alt="課表週視圖" width="234"> | <img src="docs/screenshots/zh-TW/day.webp" alt="課表日視圖" width="234"> | <img src="docs/screenshots/zh-TW/zoom.webp" alt="雙指縮放" width="234"> |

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

學校外掛負責匯入課表，獨立元件提供擴充功能。可在應用程式市集安裝，也可匯入發布頁中的 ZIP。可用功能和最低版本以各套件說明為準。

| 項目 | 功能 |
|---|---|
| [長江大學教務](https://github.com/cursimple/YangtzU_course_plugin) | 匯入教務課表，提供成績、學籍、培養計畫和學分查詢。 |
| [雨課堂通知](https://github.com/cursimple/YuKeTang_notice_plugin) | 同步作業、考試、課程公告及課件任務，提供提醒、日曆與桌面卡片。 |
| [多平台通知](https://github.com/cursimple/cursimple-notify-component) | 依接收目標設定提醒轉送，支援微信、QQ、飛書、企業微信、釘釘、電郵等管道。 |

外掛與擴充元件各自管理市場來源。可新增其他註冊表或個別儲存庫。私人 GitHub 儲存庫使用具備對應讀取權限的權杖，保存在本機。安裝後從元件自己的首頁登入或綁定通知管道。

## 常見問題

<details>
<summary>通知沒有跳出或鬧鐘沒響</summary>

在「設定 → 權限」檢查通知、通知管道和精確鬧鐘，再檢查省電限制、背景執行與勿擾模式。強制停止應用程式後請重新開啟。

</details>

<details>
<summary>教務匯入失敗或缺課</summary>

確認登入後進入正確學期的課表頁。檢查課名、週次及節次是否齊全，再試專用外掛或通用匯入。回報時請附上學校、學期、版本與去識別化資訊。

</details>

<details>
<summary>筆記 QR Code 容量不足</summary>

包含圖片、附件或大量文字時，請選擇課簡筆記檔案。接收方可先預覽，再確認匯入。

</details>

## 從原始碼建置

使用 JDK 17 與包含 `platforms;android-36` 的 Android SDK。

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew testDebugUnitTest lintDebug
```

簽章和發布流程請參考[開發說明](README_dev.md)。版本在 `gradle.properties` 維護。開發學校外掛或擴充元件請閱讀[外掛開發指南](docs/plugin-system.md)。

## 回報與參與

- [提交問題](https://github.com/cursimple/cursimple-app/issues)
- [使用交流](https://github.com/cursimple/cursimple-app/discussions)
- [貢獻學校外掛](https://github.com/cursimple/cursimple-plugins)
- [貢獻擴充元件](https://github.com/cursimple/cursimple-components#contribute)

## 開源授權

[MIT License](LICENSE) · Copyright © 2026 CurSimple
