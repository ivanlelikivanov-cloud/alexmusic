# АлексМьюзик — Android

Музыкальный агрегатор для Android: поиск и воспроизведение музыки из Jamendo, SoundCloud, Audius, Deezer, Internet Archive, Radio Browser и SomaFM.

## Требования

- **JDK 17** (встроен в Android Studio Hedgehog+)
- **Android Studio** Hedgehog (2023.1) или новее
- **Android SDK** API 34 (compileSdk)
- **Минимальный Android**: 9 (API 28)

## Сборка

### 1. Открыть проект

Откройте папку `android/` в Android Studio. Studio автоматически скачает Gradle 8.7 и зависимости.

### 2. API-ключи (опционально)

Скопируйте `local.properties.example` → `local.properties` и заполните ключи:

```properties
# Jamendo (бесплатно): https://developer.jamendo.com
JAMENDO_CLIENT_ID=ваш_ключ

# SoundCloud (бесплатно): https://developers.soundcloud.com
SOUNDCLOUD_CLIENT_ID=ваш_ключ

# Deezer (бесплатно): https://developers.deezer.com
DEEZER_API_KEY=ваш_ключ
```

Без ключей адаптеры SoundCloud и Jamendo будут отключены, остальные работают без авторизации.

### 3. Запуск

- **Debug**: `Run 'app'`
- **Release APK**: `Build → Build Bundle(s) / APK(s) → Build APK(s)`

APK появится в `app/build/outputs/apk/release/`.

## Архитектура

```
com.alexmusic.app
├── AlexMusicApp.kt          — Application (@HiltAndroidApp)
├── MainActivity.kt          — Entry point, Compose root
├── di/                      — Hilt modules (App, Network, Database, Player, Repository, Adapter)
├── domain/
│   ├── model/               — Track, RadioStation, MusicSource, AudioQuality
│   └── repository/          — TrackRepository, RadioRepository (interfaces)
├── data/
│   ├── local/               — Room: entities, DAOs, AlexMusicDatabase
│   ├── remote/              — Platform adapters (Jamendo, SoundCloud, Audius, Deezer, Archive, RadioBrowser, SomaFM)
│   └── repository/          — TrackRepositoryImpl, RadioRepositoryImpl
├── network/                 — NetworkConfig (DNS, TLS, DPI), SmartRouter (failover, diagnostics)
├── drm/                     — DrmCompatibilityEngine (Widevine detection, license diagnostics)
├── player/                  — PlayerManager (ExoPlayer + MediaSession), AlexMusicMediaService
└── ui/
    ├── theme/               — Color, Theme, Typography (dark Spotify-like)
    ├── navigation/          — NavGraph, destinations
    ├── components/          — TrackListItem, MiniPlayerBar, SourceBadge
    ├── screens/             — Home, Search, Library, Radio, Settings, Player
    └── viewmodel/           — HomeVM, SearchVM, LibraryVM, RadioVM, SettingsVM, PlayerVM
```

## Подключённые источники

| Источник | API-ключ | Тип | Бесплатно |
|----------|----------|-----|-----------|
| Jamendo | `client_id` | Треки (CC) | ✅ |
| SoundCloud | `client_id` | Треки | ✅ (превью) |
| Audius | — | Треки (decentralised) | ✅ |
| Deezer | — | Треки (30s превью) | ✅ |
| Internet Archive | — | Записи | ✅ |
| Radio Browser | — | Станции | ✅ |
| SomaFM | — | Каналы | ✅ |

## DRM

Движок `DrmCompatibilityEngine`:
- Автоопределение схемы (Widevine / PlayReady / FairPlay / HLS AES-128)
- Диагностика ошибок лицензирования (human-readable)
- Проверка уровня безопасности Widevine (L1/L3)
- Построение MediaSource с DRM-сессией
- Fallback на альтернативный источник при DRM-сбое

## Тесты

```bash
cd android
./gradlew test          # unit tests
./gradlew connectedAndroidTest  # instrumented (needs device/emulator)
```

## Лицензия

MIT — свободное использование, без рекламы и подписок.
