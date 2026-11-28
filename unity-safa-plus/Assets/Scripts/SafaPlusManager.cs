using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using UnityEngine;

namespace SafaPlus
{
    /// <summary>
    /// Central controller for Safa+ (Android & iOS) managing prayer calculation,
    /// custom monthly schedule storage in persistentDataPath, and 3D compass updates.
    /// </summary>
    public class SafaPlusManager : MonoBehaviour
    {
        [SerializeField] private Compass3DController compass3D;

        private string DatabasePath => Path.Combine(Application.persistentDataPath, "safa_custom_months.json");
        private string SettingsPath => Path.Combine(Application.persistentDataPath, "safa_settings.json");

        public PrayerSettings Settings { get; private set; } = new PrayerSettings();
        public CustomScheduleDatabase CustomDatabase { get; private set; } = new CustomScheduleDatabase();

        private void Awake()
        {
            LoadSettings();
            LoadCustomSchedules();
            if (compass3D != null)
            {
                compass3D.SetLocation(Settings.latitude, Settings.longitude);
            }
        }

        public List<DailyPrayerTimes> GetMonthSchedule(int year, int month)
        {
            var calculated = PrayerCalculator.CalculateMonth(year, month, Settings);
            var activeCustom = CustomDatabase.schedules.FirstOrDefault(s => s.year == year && s.month == month && s.isActive);
            if (activeCustom == null) return calculated;

            var byDay = activeCustom.days.ToDictionary(d => d.day);
            for (int i = 0; i < calculated.Count; i++)
            {
                if (byDay.TryGetValue(calculated[i].day, out var overrideDay))
                {
                    calculated[i] = overrideDay;
                }
            }
            return calculated;
        }

        public void ImportCustomMonthCsv(string csvText, int year, int month, string title)
        {
            var parsed = MonthlyScheduleParser.ParseCsv(csvText, year, month, title);
            if (parsed.days.Count == 0) return;

            foreach (var existing in CustomDatabase.schedules.Where(s => s.year == parsed.year && s.month == parsed.month))
            {
                existing.isActive = false;
            }
            CustomDatabase.schedules.Add(parsed);
            SaveCustomSchedules();
        }

        public void UpdateLocation(string name, double lat, double lon, double utcOffset)
        {
            Settings.locationName = name;
            Settings.latitude = lat;
            Settings.longitude = lon;
            Settings.utcOffsetHours = utcOffset;
            SaveSettings();
            if (compass3D != null)
            {
                compass3D.SetLocation(lat, lon);
            }
        }

        private void LoadSettings()
        {
            if (!File.Exists(SettingsPath)) return;
            Settings = JsonUtility.FromJson<PrayerSettings>(File.ReadAllText(SettingsPath)) ?? new PrayerSettings();
        }

        private void SaveSettings() => File.WriteAllText(SettingsPath, JsonUtility.ToJson(Settings, true));

        private void LoadCustomSchedules()
        {
            if (!File.Exists(DatabasePath)) return;
            CustomDatabase = JsonUtility.FromJson<CustomScheduleDatabase>(File.ReadAllText(DatabasePath))
                             ?? new CustomScheduleDatabase();
        }

        private void SaveCustomSchedules() => File.WriteAllText(DatabasePath, JsonUtility.ToJson(CustomDatabase, true));
    }
}
