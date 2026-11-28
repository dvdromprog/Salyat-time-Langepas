using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;
using System.Text.RegularExpressions;
using UnityEngine;

namespace SafaPlus
{
    public static class MonthlyScheduleParser
    {
        public static CustomMonthSchedule ParseCsv(string rawCsv, int defaultYear, int defaultMonth, string title)
        {
            var result = new CustomMonthSchedule
            {
                id = Guid.NewGuid().ToString("N"),
                name = string.IsNullOrWhiteSpace(title) ? $"Расписание {defaultMonth:00}.{defaultYear}" : title.Trim(),
                year = defaultYear,
                month = defaultMonth,
                sourceFormat = "CSV",
                isActive = true
            };

            if (string.IsNullOrWhiteSpace(rawCsv)) return result;

            var lines = rawCsv.Replace("\uFEFF", "").Split(new[] { '\r', '\n' }, StringSplitOptions.RemoveEmptyEntries);
            if (lines.Length == 0) return result;

            char delimiter = lines[0].Contains(';') ? ';' : (lines[0].Contains('\t') ? '\t' : ',');
            int startIdx = lines[0].ToLowerInvariant().Contains("fajr") || lines[0].ToLowerInvariant().Contains("фаджр") ? 1 : 0;

            for (int i = startIdx; i < lines.Length; i++)
            {
                var cols = lines[i].Trim().Split(delimiter);
                if (cols.Length < 7) continue;

                if (!TryParseDay(cols[0], out int day, out int? ymYear, out int? ymMonth)) continue;
                if (result.days.Count == 0 && ymYear.HasValue && ymMonth.HasValue)
                {
                    result.year = ymYear.Value;
                    result.month = ymMonth.Value;
                }

                if (!TryParseTime(cols[1], out int fajr) ||
                    !TryParseTime(cols[2], out int sunrise) ||
                    !TryParseTime(cols[3], out int dhuhr) ||
                    !TryParseTime(cols[4], out int asr) ||
                    !TryParseTime(cols[5], out int maghrib) ||
                    !TryParseTime(cols[6], out int isha))
                {
                    continue;
                }

                result.days.Add(new DailyPrayerTimes
                {
                    year = result.year,
                    month = result.month,
                    day = day,
                    fajrMin = fajr,
                    sunriseMin = sunrise,
                    dhuhrMin = dhuhr,
                    asrMin = asr,
                    maghribMin = maghrib,
                    ishaMin = isha,
                    source = ScheduleSource.CustomMonthly,
                    customScheduleName = result.name
                });
            }

            return result;
        }

        public static CustomMonthSchedule ParseJson(string rawJson)
        {
            return JsonUtility.FromJson<CustomMonthSchedule>(rawJson);
        }

        public static string ExportCsv(List<DailyPrayerTimes> days)
        {
            var sb = new StringBuilder();
            sb.AppendLine("День;Фаджр;Восход;Зухр;Аср;Магриб;Иша");
            foreach (var d in days)
            {
                sb.AppendLine($"{d.day};{DailyPrayerTimes.FormatMinutes(d.fajrMin)};{DailyPrayerTimes.FormatMinutes(d.sunriseMin)};{DailyPrayerTimes.FormatMinutes(d.dhuhrMin)};{DailyPrayerTimes.FormatMinutes(d.asrMin)};{DailyPrayerTimes.FormatMinutes(d.maghribMin)};{DailyPrayerTimes.FormatMinutes(d.ishaMin)}");
            }
            return sb.ToString();
        }

        private static bool TryParseTime(string raw, out int minutes)
        {
            minutes = 0;
            string cleaned = raw.Trim().Trim('"', '\'').Replace('.', ':');
            var m = Regex.Match(cleaned, @"^(\d{1,2}):(\d{2})(?::\d{2})?$");
            if (!m.Success) return false;
            int h = int.Parse(m.Groups[1].Value, CultureInfo.InvariantCulture);
            int min = int.Parse(m.Groups[2].Value, CultureInfo.InvariantCulture);
            if (h < 0 || h > 23 || min < 0 || min > 59) return false;
            minutes = h * 60 + min;
            return true;
        }

        private static bool TryParseDay(string raw, out int day, out int? year, out int? month)
        {
            day = 0; year = null; month = null;
            string cleaned = raw.Trim().Trim('"', '\'');
            var ruDate = Regex.Match(cleaned, @"^(\d{1,2})\.(\d{1,2})\.(\d{4})$");
            if (ruDate.Success)
            {
                day = int.Parse(ruDate.Groups[1].Value, CultureInfo.InvariantCulture);
                month = int.Parse(ruDate.Groups[2].Value, CultureInfo.InvariantCulture);
                year = int.Parse(ruDate.Groups[3].Value, CultureInfo.InvariantCulture);
                return day is >= 1 and <= 31;
            }
            return int.TryParse(cleaned, out day) && day is >= 1 and <= 31;
        }
    }
}
