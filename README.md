# 晴雨天氣 (WeatherLite)

極致輕量、超省電、專為台灣設計的純原生 Android 天氣預報與災防警報 App（APK 僅約 **41 KB**，無任何龐大第三方框架，背景 **0 常駐服務**）。

## 核心功能

* **未來 7 天天氣預報**：即時氣溫、體感溫度、濕度、風速、每日高低溫、**每日降雨機率**與**每日日出／日落時間**（資料來源：Open-Meteo，免 API Key）。
* **台灣官方颱風警報 & 停班停課即時連動**：
  * **中央氣象署颱風警報**：對接 NCDR 國家災害防救科技中心民生示警（`AlertType=5`），自動過濾過期歷史紀錄與已解除警報。
  * **所在縣市停班停課**：優先直抓行政院人事行政總處官網（`dgpa.gov.tw/typh/daily/nds.html`），並內建 NCDR `AlertType=33` 雙重備援，自動比對台灣 22 縣市。
* **零 GPS 耗電定位**：支援 Wi-Fi 粗定位自動對應台灣 22 縣市（絕不喚醒 GNSS/GPS 晶片），亦可隨時手動固定縣市。
* **極致省電排程**：背景零常駐進程，採用 Android 原生 `JobScheduler`（有網才跑、隨 Doze 批次喚醒）：平時每 **3 小時**更新，遇颱風警報或停班停課自動縮短為每 **1 小時**。
* **雙尺寸深色半透明玻璃桌面小組件**：
  * `4×2` 精簡總覽（即時氣溫、今日降雨、日出日落、動態警示條、一鍵秒刷）
  * `5×2` 5 日預報＋警報寬幅卡片
  * 底部狀態列依警報等級自動切換 **綠（正常）／琥珀（颱風警報）／紅（當地停班停課）**。

## 專案結構

```text
WeatherLite/
├── AndroidManifest.xml
├── build_weather.py               # 純 Android SDK (aapt2 + javac + d8 + zipalign + apksigner) 建置腳本
├── res/
│   ├── drawable/                  # 向量圖示與深色玻璃／三色警報條樣式
│   ├── layout/                    # widget_compact.xml / widget_forecast.xml
│   └── xml/                       # 雙尺寸 AppWidgetProvider 設定
└── src/local/tb520/weather/
    ├── MainActivity.java          # 7 天預報與設定主介面
    ├── WeatherFetcher.java        # Open-Meteo / NCDR / DGPA 抓取與解析引擎
    ├── WeatherStore.java          # SharedPreferences 輕量快取與 WMO 天氣代碼轉換
    ├── WeatherJobService.java     # JobScheduler 動態省電排程
    ├── TaiwanRegions.java         # 台灣 22 縣市座標與最近縣市比對
    ├── CompactWidgetProvider.java # 4×2 精簡桌面小組件
    └── ForecastWidgetProvider.java# 5×2 五日預報桌面小組件
```

## 安裝方式

直接前往本倉庫的 [Releases](https://github.com/doctorwho132/WeatherLite/releases) 下載最新 `WeatherLite-v1.0.apk` 安裝即可（支援 Android 12+ / API 31+，免 Root）。
