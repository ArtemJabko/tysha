# Tysha («Тиша»)

**A calm, offline-first Ukrainian air-raid alerts & sleep-impact companion for Android.**
*Спокійний офлайн-френдлі Android-додаток повітряних тривог України та статистики нічного сну.*

[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9335)-9CA77E?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-B77A60?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-C2913E?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-5D664D?style=flat-square)](LICENSE)
[![Languages](https://img.shields.io/badge/UI-UK%20%7C%20EN%20%7C%20RU-74655C?style=flat-square)](#українською)

[English](#overview) · [Українською](#українською)

---

## Overview

**Tysha** (*«Тиша»* — Ukrainian for *quietness* / *silence*) is an open-source Android client for monitoring Ukrainian air-raid alerts without alarmist visual noise. It pairs a **bundled offline vector map of all 27 regions** with **local sleep-impact analytics**, **quiet-night notification controls**, and a **Jetpack Glance home-screen widget**.

> Built with zero ads, zero analytics SDKs, zero third-party map trackers, and zero mandatory accounts.

---

## Calm Design Philosophy

Most alert apps lean on high-stress neon-red and pure-black interfaces that keep your nervous system on edge even when the sky is clear. Tysha takes the opposite approach — a warm, tactile paper palette inspired by [rienquunreve.com](https://rienquunreve.com):

| Role | Light (*Warm Paper*) | Night (*Espresso Paper*) | Meaning |
| --- | --- | --- | --- |
| Background / Surface | `#FAF5EB` / `#F2E8D9` | `#1E1916` / `#27201C` | Soft paper canvas that stays comfortable at 3 AM |
| Elevated Card | `#FFFCF8` | `#2F2722` | Crisp hierarchy without harsh glare |
| Ink / Muted | `#493E39` / `#74655C` | `#F3E9DC` / `#BBA99B` | High-contrast warm typography |
| **Clear** (*Sage*) | `#9CA77E` / `#5D664D` | `#A9B58B` | Quiet sky, all clear |
| **Partial** (*Amber / Tape*) | `#ECD5AA` / `#C2913E` | `#D9BC82` | Raion- or hromada-level alert |
| **Active** (*Terracotta*) | `#B77A60` / `#AC765D` | `#D39A7E` | Region-wide alert — unmistakable yet grounded |

- **Theme modes**: `Light`, `Night`, and `System`, plus an optional **Android 12+ Material You dynamic colors** toggle.
- **Quiet-night notifications**: Configurable quiet window (default `23:00–07:00` `Europe/Kyiv`) with an option to keep only your primary region loud at night while muting secondary watched regions.
- **Localized UI**: Ukrainian (`uk`, default), English (`en`), and Russian (`ru`) via Android per-app language configuration.

---

## Honest Data Sources

Tysha is deliberately transparent about where alert statuses come from and what requires user-owned credentials:

1. **Default zero-auth feed — [Ubilling Aerial Alerts](https://ubilling.net.ua/aerialalerts/)**
   - Works out of the box with no API key or registration, providing oblast-level air-raid statuses across Ukraine.
   - Automatically falls back to the upstream `?source=aiu` mirror when the primary endpoint fails.
   - Respects upstream infrastructure with a polite `User-Agent: Tysha/1.0 (+https://rienquunreve.com)` header and a `20s` client-side minimum fetch interval.
   - Safely normalizes `1970-01-01` sentinel timestamps returned by upstream mirrors to `null` (unknown change time) instead of displaying bogus 1970 dates.
2. **Optional official [`alerts.in.ua` API v1](https://api.alerts.in.ua/v1/alerts/active.json)**
   - If you have your own personal `alerts.in.ua` API token, you can enter it locally in Settings (stored only in on-device Jetpack DataStore).
   - Unlocks detailed threat types (`air_raid`, `artillery_shelling`, `urban_fights`, `chemical`, `nuclear`) and **partial raion/hromada** alert granularity.
   - Automatically falls back to the open Ubilling feed if the token is empty or temporarily unreachable.
3. **No Diia.Signature (`Дія.Підпис`) bypass — ever**
   - Official Ukrainian alert APIs verify developer/personal token requests through **Diia.Signature**. Tysha **does not** bundle a shared or leaked token, scrape private endpoints, or attempt to circumvent Diia.Signature authentication in any way.
4. **Offline Demo Mode**
   - Includes a deterministic offline snapshot and 14-day synthetic history (`DemoAlertsProvider`) so you can inspect the map, sleep charts, and widgets completely offline.

> **Safety note:** Tysha is a personal/community informational tool. During emergencies, always rely on official civil defense channels and sirens from the State Emergency Service of Ukraine (ДСНС).

---

## Interactive Vector Map & Sleep-Impact Stats

### Bundled Offline Vector Map
- Stored locally in [`app/src/main/assets/ukraine_map.json`](app/src/main/assets/ukraine_map.json) — **25 oblast / AR Crimea polygons + 2 special-status city pins** (Kyiv and Sevastopol), covering all 27 regions in `UkraineRegions`.
- Pure Compose vector rendering with ray-casting point-in-polygon hit-testing (`UkraineMapLoader.hitTest`) and city-pin priority (`CITY_HIT_RADIUS = 22f`), so tapping Kyiv cleanly selects `м. Київ` over surrounding `Київська область`.
- Zero map SDK bloat, zero network tile fetches, instant load offline.

### Local Sleep-Impact Analytics
- Every alert start/end transition for your watched regions is recorded locally in Room (`tysha.db` — `alert_history` & `cached_status`).
- `AlertStatsCalculator` computes all statistics strictly in `Europe/Kyiv` time:
  - **Total alert minutes** and **night-window overlap minutes** (default `23:00–07:00`, accurately handling midnight wrap-around and multi-day spans).
  - **Alert count**, **longest single alert**, and **per-day totals & night breakdowns** for multi-day windows (7/14/30 days).
  - **Interval merging** so overlapping records never double-count minutes, plus accurate clipping of ongoing (`endedAtMs == null`) alerts to the current timestamp.

---

## Architecture & Tech Stack

| Layer | Technology |
| --- | --- |
| Language & Build | Kotlin `2.0.21`, JDK 17, AGP `8.7.3`, KSP, `minSdk 26` / `targetSdk 35` |
| UI & Navigation | Jetpack Compose (BOM `2024.12.01`), Material 3, Navigation Compose `2.8.5` |
| Local Storage | Room `2.6.1` (`TyshaDatabase`), Jetpack DataStore Preferences `1.1.1` |
| Networking & JSON | OkHttp `4.12.0`, `kotlinx-serialization-json` `1.7.3`, Kotlin Coroutines `1.9.0` |
| Background & Widget | WorkManager `2.10.0` (15–60 min sync), Jetpack Glance `1.1.1` |
| Unit Tests | JUnit 4, Google Truth, `kotlinx-coroutines-test`, OkHttp `MockWebServer` |

```text
app/src/main/java/ua/rienquunreve/tysha/
├── TyshaApp.kt & AppContainer.kt     # Manual DI container (zero Hilt overhead)
├── domain/
│   ├── model/Models.kt               # UkraineRegions (27), AlertState, ThreatType, stats models
│   ├── map/UkraineMapLoader.kt       # Offline GeoJSON-derived polygon loader & hit-tester
│   └── stats/AlertStatsCalculator.kt # Kyiv-time night-overlap & sleep-impact calculator
├── data/
│   ├── provider/AlertsProvider.kt    # Ubilling, optional alerts.in.ua, offline Demo providers
│   ├── db/Database.kt                # Room entities, DAO, TyshaDatabase
│   ├── prefs/SettingsRepository.kt   # DataStore settings (theme, regions, night window, token)
│   └── repo/AlertsRepository.kt      # Offline cache, provider fallback, transition diffing
├── sync/                             # WorkManager periodic refresh worker
├── notify/                           # Quiet-night aware notification channels & dispatch
├── widget/                           # Jetpack Glance home-screen status widget
└── ui/                               # Compose screens & warm paper Material 3 theme
```

---

## Building from Source

### Prerequisites
- **JDK 17**
- **Android SDK 35** (`compileSdk = 35`, `minSdk = 26`)

### Commands

```bash
# Build debug APK (applicationId: ua.rienquunreve.tysha.debug)
./gradlew assembleDebug

# Run JVM unit tests (providers, MockWebServer, offline map hit-test, sleep stats)
./gradlew testDebugUnitTest

# Build unsigned minified release APK (works out of the box for forks)
./gradlew assembleRelease
```

### Signed Release Builds (Optional)

Copy [`keystore.properties.example`](keystore.properties.example) to `keystore.properties` (git-ignored) and provide your keystore details, or set the following environment variables before running `./gradlew assembleRelease`:

- `TYSHA_KEYSTORE_FILE`
- `TYSHA_KEYSTORE_PASSWORD`
- `TYSHA_KEY_ALIAS`
- `TYSHA_KEY_PASSWORD`

Release builds enable R8 code shrinking and resource shrinking using [`app/proguard-rules.pro`](app/proguard-rules.pro).

---

## Українською

### Про додаток

**Тиша (Tysha)** — відкритий Android-додаток для спостереження за повітряними тривогами в Україні без тривожного візуального перевантаження. Додаток поєднує **офлайн векторну мапу всіх 27 регіонів**, **локальну статистику впливу тривог на нічний сон**, **налаштування тихої ночі для сповіщень** та **віджет на головний екран (Jetpack Glance)**.

- Без реклами, трекерів, сторонніх картографічних SDK та обов'язкової реєстрації.
- Інтерфейс доступний українською (за замовчуванням), англійською та російською мовами.

### Філософія спокійного дизайну

Замість агресивного червоно-чорного інтерфейсу **Тиша** використовує теплу паперову палітру у стилі [rienquunreve.com](https://rienquunreve.com):
- **Світла тема** (`#FAF5EB` папір, `#493E39` чорнило), **Нічна тема** (`#1E1916` темний еспресо, комфортний о 3-й ночі), **Системна тема** та опційне увімкнення **Material You (Android 12+)**.
- Спокійне кодування станів: **шавлієвий** (`#9CA77E`) — відбій / тихо, **теплий бурштиновий** (`#C2913E`) — часткова тривога по району чи громаді, **теракотовий** (`#B77A60` / `#D39A7E`) — активна тривога в області.
- **Тиха ніч** (`23:00–07:00` за київським часом, налаштовується) з можливістю залишити гучні сповіщення лише для основного регіону.

### Чесні джерела даних

1. **Відкритий фід без авторизації — [Ubilling Aerial Alerts](https://ubilling.net.ua/aerialalerts/)**
   - Працює одразу після встановлення без токенів та реєстрації (обласний рівень), з автоматичним резервним перемиканням на `?source=aiu`.
   - Поважає сервер: ввічливий заголовок `User-Agent`, мінімальний інтервал запитів `20 с` та безпечна обробка дат-заглушок `1970-01-01`.
2. **Опційний офіційний API [`alerts.in.ua` v1](https://api.alerts.in.ua/v1/alerts/active.json)**
   - Якщо у вас є власний персональний токен `alerts.in.ua`, ви можете ввести його в Налаштуваннях (зберігається виключно локально на пристрої).
   - Відкриває типи загроз (`air_raid`, `artillery_shelling`, `urban_fights`, `chemical`, `nuclear`) та часткові тривоги по районах і громадах. Якщо токен не вказано або сервіс тимчасово недоступний — додаток автоматично повертається до відкритого Ubilling-фіду.
3. **Жодного обходу «Дія.Підпис»**
   - **Тиша** принципово **не** вшиває чужі або спільні токени, не скрапить закриті ендпоїнти та жодним чином не обходить верифікацію через **Дія.Підпис**, якої вимагають офіційні провайдери API.
4. **Офлайн демо-режим**
   - Вбудований детермінований демо-провайдер із 14-денною історією для тестування інтерфейсу без мережі.

> **Важливо:** додаток має інформаційний характер. Під час небезпеки завжди орієнтуйтеся на офіційні сигнали сирен та повідомлення ДСНС України.

### Векторна мапа та статистика сну

- **Офлайн векторна мапа** (`ukraine_map.json`): 25 полігонів областей та АР Крим + 2 окремі мітки міст зі спеціальним статусом (м. Київ та Севастополь), ray-casting перевірка натискань із пріоритетом міських міток.
- **Статистика нічного сну** (`AlertStatsCalculator` + Room): фіксує початок і відбій тривог локально за київським часом (`Europe/Kyiv`), рахує загальну тривалість, перетин із нічним вікном (включно з переходом через північ і багатоденними інтервалами), найдовшу тривогу та розподіл по днях.

---

## License

Released under the **MIT License** — Copyright © 2026 [rienquunreve](https://rienquunreve.com). See [LICENSE](LICENSE) for details.
