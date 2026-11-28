using System;
using System.Collections.Generic;
using System.Globalization;

namespace SafaPlus
{
    public enum PrayerType
    {
        Fajr,
        Sunrise,
        Dhuhr,
        Asr,
        Maghrib,
        Isha
    }

    public enum CalculationMethod
    {
        DumRf,
        Mwl,
        Diyanet,
        Isna,
        Egypt,
        UmmAlQura,
        Custom
    }

    public enum AsrMethod
    {
        Shafi = 1,
        Hanafi = 2
    }

    public enum HighLatitudeRule
    {
        AngleBased,
        MidNight,
        OneSeventh,
        None
    }

    public enum ScheduleSource
    {
        Astronomical,
        CustomMonthly
    }

    [Serializable]
    public class DailyPrayerTimes
    {
        public int year;
        public int month;
        public int day;
        public int fajrMin;
        public int sunriseMin;
        public int dhuhrMin;
        public int asrMin;
        public int maghribMin;
        public int ishaMin;
        public ScheduleSource source = ScheduleSource.Astronomical;
        public string customScheduleName = "";

        public int GetMinute(PrayerType type) => type switch
        {
            PrayerType.Fajr => fajrMin,
            PrayerType.Sunrise => sunriseMin,
            PrayerType.Dhuhr => dhuhrMin,
            PrayerType.Asr => asrMin,
            PrayerType.Maghrib => maghribMin,
            PrayerType.Isha => ishaMin,
            _ => fajrMin
        };

        public static string FormatMinutes(int totalMinutes)
        {
            int wrapped = ((totalMinutes % 1440) + 1440) % 1440;
            return string.Format(CultureInfo.InvariantCulture, "{0:00}:{1:00}", wrapped / 60, wrapped % 60);
        }
    }

    [Serializable]
    public class CustomMonthSchedule
    {
        public string id;
        public string name;
        public int year;
        public int month;
        public string sourceFormat;
        public bool isActive;
        public List<DailyPrayerTimes> days = new List<DailyPrayerTimes>();
    }

    [Serializable]
    public class CustomScheduleDatabase
    {
        public List<CustomMonthSchedule> schedules = new List<CustomMonthSchedule>();
    }

    [Serializable]
    public class PrayerSettings
    {
        public string locationName = "Москва";
        public double latitude = 55.7558;
        public double longitude = 37.6173;
        public double utcOffsetHours = 3.0;
        public CalculationMethod method = CalculationMethod.DumRf;
        public double customFajrAngle = 18.0;
        public double customIshaAngle = 17.0;
        public AsrMethod asrMethod = AsrMethod.Hanafi;
        public HighLatitudeRule highLatitudeRule = HighLatitudeRule.AngleBased;
    }

    public readonly struct QiblaInfo
    {
        public readonly double BearingDegrees;
        public readonly double DistanceKm;

        public QiblaInfo(double bearingDegrees, double distanceKm)
        {
            BearingDegrees = bearingDegrees;
            DistanceKm = distanceKm;
        }
    }
}
