# Safa+ для Unity (Android & iOS)

В этой папке находится кроссплатформенный код на **C# для Unity** (единая логика и 3D-компас для Android и iOS):

- `Assets/Scripts/PrayerModels.cs` — модели молитв, методов расчёта и пользовательских расписаний.
- `Assets/Scripts/PrayerCalculator.cs` — астрономический расчёт намазов + вычисление азимута и расстояния до Каабы.
- `Assets/Scripts/MonthlyScheduleParser.cs` — загрузка/экспорт пользовательских месячных таблиц (CSV и JSON).
- `Assets/Scripts/Compass3DController.cs` — 3D-компас Киблы с наклоном устройства (`Input.compass` + `Input.acceleration`) и плавным поворотом 3D-стрелки.
- `Assets/Scripts/SafaPlusManager.cs` — управление настройками и локальным сохранением загруженных месяцев.
- `Assets/Icons/safa_plus_icon.png` — готовая иконка `Safa+` (512×512).

## Как собрать в Unity

1. Откройте папку `unity-safa-plus` в **Unity Hub** (рекомендуется Unity 2022.3 LTS или Unity 6).
2. В **Project Settings → Player** укажите:
   - **Product Name**: `Safa+`
   - **Default Icon**: `Assets/Icons/safa_plus_icon.png`
3. На главной сцене создайте 3D-объект компаса (кольцо и 3D-стрелка) и привяжите `Compass3DController` + `SafaPlusManager`.
4. Для сборки Android APK через GitHub Actions (`.github/workflows/unity-build-apk.yml`) добавьте в **GitHub Settings → Secrets and variables → Actions** ключ `UNITY_LICENSE` (или `UNITY_EMAIL` + `UNITY_PASSWORD`).
