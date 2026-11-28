# Safa+ — Время молитвы, 3D-компас Киблы и свои расписания на месяц

Приложение для определения времени намаза с астрономическим расчётом, **3D-компасом Киблы** и загрузкой собственных месячных вычислений (CSV / JSON).

## Состав репозитория

1. **Готовое Android-приложение (`app/`)** на Kotlin + Jetpack Compose — собирается напрямую в APK здесь и в GitHub Actions.
2. **Кроссплатформенный порт на C# Unity (`unity-safa-plus/`)** — переписанная на C# логика расчёта молитв, парсер CSV/JSON, `Compass3DController` (3D-компас для Android & iOS) и иконка `Safa+`. Подробности в `unity-safa-plus/README_UNITY.md`.

## Получение готового APK на GitHub

- После **Push to GitHub** автоматически запускается workflow **Build Android APK** (`.github/workflows/build-apk.yml`), который собирает **`safa-plus-debug.apk`** во вкладку **Actions** (и в **Releases** при теге `v*`).
- Для сборки именно **Unity-версии** в GitHub предусмотрен ручной workflow `.github/workflows/unity-build-apk.yml` (требует добавления секрета `UNITY_LICENSE` в настройках репозитория GitHub).
