using System;
using System.Collections.Generic;

namespace SafaPlus
{
    public static class PrayerCalculator
    {
        public static DailyPrayerTimes CalculateDay(int year, int month, int day, PrayerSettings settings)
        {
            double jd = JulianDate(year, month, day) - settings.longitude / (15.0 * 24.0);
            GetMethodAngles(settings, out double fajrAngle, out double? ishaAngle, out int? ishaMinutes);

            double fajr = SunAngleTime(jd, 5.0 / 24.0, fajrAngle, settings.latitude, true);
            double sunrise = SunAngleTime(jd, 6.0 / 24.0, 0.833, settings.latitude, true);
            double dhuhr = MidDay(jd, 12.0 / 24.0);
            double asr = AsrTime(jd, 13.0 / 24.0, (int)settings.asrMethod, settings.latitude);
            double sunset = SunAngleTime(jd, 18.0 / 24.0, 0.833, settings.latitude, false);
            double isha = ishaAngle.HasValue
                ? SunAngleTime(jd, 18.0 / 24.0, ishaAngle.Value, settings.latitude, false)
                : sunset;

            fajr = AdjustTimeHours(fajr * 24.0, settings.utcOffsetHours, settings.longitude);
            sunrise = AdjustTimeHours(sunrise * 24.0, settings.utcOffsetHours, settings.longitude);
            dhuhr = AdjustTimeHours(dhuhr * 24.0, settings.utcOffsetHours, settings.longitude);
            asr = AdjustTimeHours(asr * 24.0, settings.utcOffsetHours, settings.longitude);
            sunset = AdjustTimeHours(sunset * 24.0, settings.utcOffsetHours, settings.longitude);
            isha = ishaAngle.HasValue
                ? AdjustTimeHours(isha * 24.0, settings.utcOffsetHours, settings.longitude)
                : sunset + (ishaMinutes ?? 90) / 60.0;

            double nightDuration = TimeDiff(sunset, sunrise);
            if (settings.highLatitudeRule != HighLatitudeRule.None)
            {
                double fajrDiff = TimeDiff(fajr, sunrise);
                double fajrPortion = NightPortion(settings.highLatitudeRule, fajrAngle, nightDuration);
                if (double.IsNaN(fajr) || fajrDiff > fajrPortion)
                    fajr = sunrise - fajrPortion;

                if (ishaAngle.HasValue)
                {
                    double ishaDiff = TimeDiff(sunset, isha);
                    double ishaPortion = NightPortion(settings.highLatitudeRule, ishaAngle.Value, nightDuration);
                    if (double.IsNaN(isha) || ishaDiff > ishaPortion)
                        isha = sunset + ishaPortion;
                }
            }

            return new DailyPrayerTimes
            {
                year = year,
                month = month,
                day = day,
                fajrMin = ToValidMinutes(fajr, 240),
                sunriseMin = ToValidMinutes(sunrise, 360),
                dhuhrMin = ToValidMinutes(dhuhr, 750),
                asrMin = ToValidMinutes(asr, 930),
                maghribMin = ToValidMinutes(sunset, 1110),
                ishaMin = ToValidMinutes(isha, 1200),
                source = ScheduleSource.Astronomical
            };
        }

        public static List<DailyPrayerTimes> CalculateMonth(int year, int month, PrayerSettings settings)
        {
            int count = DateTime.DaysInMonth(year, month);
            var list = new List<DailyPrayerTimes>(count);
            for (int d = 1; d <= count; d++)
            {
                list.Add(CalculateDay(year, month, d, settings));
            }
            return list;
        }

        public static QiblaInfo CalculateQibla(double latitude, double longitude)
        {
            const double kaabaLat = 21.422487;
            const double kaabaLon = 39.826206;

            double lat1 = Dtr(latitude);
            double lon1 = Dtr(longitude);
            double lat2 = Dtr(kaabaLat);
            double lon2 = Dtr(kaabaLon);
            double dLon = lon2 - lon1;

            double y = Math.Sin(dLon) * Math.Cos(lat2);
            double x = Math.Cos(lat1) * Math.Sin(lat2) - Math.Sin(lat1) * Math.Cos(lat2) * Math.Cos(dLon);
            double bearing = (Rtd(Math.Atan2(y, x)) + 360.0) % 360.0;

            double dLat = lat2 - lat1;
            double a = Math.Sin(dLat / 2.0) * Math.Sin(dLat / 2.0) +
                       Math.Cos(lat1) * Math.Cos(lat2) * Math.Sin(dLon / 2.0) * Math.Sin(dLon / 2.0);
            double c = 2.0 * Math.Atan2(Math.Sqrt(a), Math.Sqrt(Math.Max(0.0, 1.0 - a)));
            return new QiblaInfo(bearing, 6371.0 * c);
        }

        private static void GetMethodAngles(PrayerSettings s, out double fajr, out double? isha, out int? ishaMins)
        {
            ishaMins = null;
            switch (s.method)
            {
                case CalculationMethod.DumRf: fajr = 18.0; isha = 18.0; break;
                case CalculationMethod.Mwl:
                case CalculationMethod.Diyanet: fajr = 18.0; isha = 17.0; break;
                case CalculationMethod.Isna: fajr = 15.0; isha = 15.0; break;
                case CalculationMethod.Egypt: fajr = 19.5; isha = 17.5; break;
                case CalculationMethod.UmmAlQura: fajr = 18.5; isha = null; ishaMins = 90; break;
                default: fajr = s.customFajrAngle; isha = s.customIshaAngle; break;
            }
        }

        private static double JulianDate(int year, int month, int day)
        {
            if (month <= 2) { year -= 1; month += 12; }
            double a = Math.Floor(year / 100.0);
            double b = 2.0 - a + Math.Floor(a / 4.0);
            return Math.Floor(365.25 * (year + 4716)) + Math.Floor(30.6001 * (month + 1)) + day + b - 1524.5;
        }

        private static (double decl, double eqt) SunPosition(double jd)
        {
            double d = jd - 2451545.0;
            double g = FixAngle(357.529 + 0.98560028 * d);
            double q = FixAngle(280.459 + 0.98564736 * d);
            double l = FixAngle(q + 1.915 * Dsin(g) + 0.020 * Dsin(2 * g));
            double e = 23.439 - 0.00000036 * d;
            double ra = Darctan2(Dcos(e) * Dsin(l), Dcos(l)) / 15.0;
            double eqt = q / 15.0 - FixHour(ra);
            double decl = Darcsin(Dsin(e) * Dsin(l));
            return (decl, eqt);
        }

        private static double MidDay(double jd, double frac) => FixHour(12.0 - SunPosition(jd + frac).eqt) / 24.0;

        private static double SunAngleTime(double jd, double frac, double angle, double lat, bool ccw)
        {
            double decl = SunPosition(jd + frac).decl;
            double noon = MidDay(jd, frac) * 24.0;
            double cosT = (-Dsin(angle) - Dsin(decl) * Dsin(lat)) / (Dcos(decl) * Dcos(lat));
            if (cosT < -1.0 || cosT > 1.0) return double.NaN;
            double t = Darccos(cosT) / 15.0;
            return (noon + (ccw ? -t : t)) / 24.0;
        }

        private static double AsrTime(double jd, double frac, int factor, double lat)
        {
            double decl = SunPosition(jd + frac).decl;
            double angle = -Darccot(factor + Dtan(Math.Abs(lat - decl)));
            return SunAngleTime(jd, frac, angle, lat, false);
        }

        private static double AdjustTimeHours(double hours, double tz, double lon)
            => double.IsNaN(hours) ? double.NaN : FixHour(hours + tz - lon / 15.0);

        private static double NightPortion(HighLatitudeRule rule, double angle, double nightHours) => rule switch
        {
            HighLatitudeRule.AngleBased => (angle / 60.0) * nightHours,
            HighLatitudeRule.MidNight => 0.5 * nightHours,
            HighLatitudeRule.OneSeventh => (1.0 / 7.0) * nightHours,
            _ => 0.0
        };

        private static double TimeDiff(double t1, double t2)
            => (double.IsNaN(t1) || double.IsNaN(t2)) ? double.NaN : FixHour(t2 - t1);

        private static int ToValidMinutes(double hours, int fallback)
            => (double.IsNaN(hours) || double.IsInfinity(hours)) ? fallback : (((int)Math.Round(hours * 60.0) % 1440) + 1440) % 1440;

        private static double FixAngle(double a) { double r = a - 360.0 * Math.Floor(a / 360.0); return r < 0 ? r + 360.0 : r; }
        private static double FixHour(double a) { double r = a - 24.0 * Math.Floor(a / 24.0); return r < 0 ? r + 24.0 : r; }
        private static double Dtr(double d) => d * Math.PI / 180.0;
        private static double Rtd(double r) => r * 180.0 / Math.PI;
        private static double Dsin(double d) => Math.Sin(Dtr(d));
        private static double Dcos(double d) => Math.Cos(Dtr(d));
        private static double Dtan(double d) => Math.Tan(Dtr(d));
        private static double Darcsin(double x) => Rtd(Math.Asin(Math.Clamp(x, -1.0, 1.0)));
        private static double Darccos(double x) => Rtd(Math.Acos(Math.Clamp(x, -1.0, 1.0)));
        private static double Darctan2(double y, double x) => Rtd(Math.Atan2(y, x));
        private static double Darccot(double x) => Rtd(Math.Atan(1.0 / x));
    }
}
