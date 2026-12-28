package local.tb520.weather;

import android.content.*;
import org.json.*;
import java.util.*;

public final class WeatherStore {
    static final String PREFS = "weather_lite_v1";

    public static final class DayForecast {
        public String date;
        public String weekday;
        public int wmoCode;
        public double tMin;
        public double tMax;
        public int rainProb;
        public String sunrise;
        public String sunset;
    }

    public static final class Snapshot {
        public String cityName = "臺北市";
        public String locSource = "預設";
        public double curTemp = Double.NaN;
        public double feelsLike = Double.NaN;
        public int humidity = -1;
        public double windKmh = Double.NaN;
        public int curWmo = -1;
        public long updatedMs = 0;
        public List<DayForecast> days = new ArrayList<>();

        public boolean typhoonActive = false;
        public String typhoonTitle = "";
        public String typhoonDetail = "";
        public String typhoonUpdated = "";

        // 0 = normal, 1 = partial / attention, 2 = full suspension
        public int dgpaLevel = 0;
        public String dgpaSummary = "正常上班上課";
        public String dgpaUpdated = "";
        public String dgpaSource = "";
        public String lastError = "";
    }

    static SharedPreferences sp(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isAutoLocate(Context ctx) {
        return sp(ctx).getBoolean("auto_locate", true);
    }

    public static void setAutoLocate(Context ctx, boolean on) {
        sp(ctx).edit().putBoolean("auto_locate", on).apply();
    }

    public static int getManualCityIdx(Context ctx) {
        int idx = sp(ctx).getInt("manual_city_idx", 0);
        if (idx < 0 || idx >= TaiwanRegions.ALL.length) return 0;
        return idx;
    }

    public static void setManualCityIdx(Context ctx, int idx) {
        sp(ctx).edit().putInt("manual_city_idx", Math.max(0, Math.min(TaiwanRegions.ALL.length - 1, idx))).apply();
    }

    public static void save(Context ctx, Snapshot s) {
        try {
            JSONObject o = new JSONObject();
            o.put("cityName", s.cityName);
            o.put("locSource", s.locSource);
            o.put("curTemp", Double.isNaN(s.curTemp) ? -999 : s.curTemp);
            o.put("feelsLike", Double.isNaN(s.feelsLike) ? -999 : s.feelsLike);
            o.put("humidity", s.humidity);
            o.put("windKmh", Double.isNaN(s.windKmh) ? -999 : s.windKmh);
            o.put("curWmo", s.curWmo);
            o.put("updatedMs", s.updatedMs);
            o.put("typhoonActive", s.typhoonActive);
            o.put("typhoonTitle", s.typhoonTitle);
            o.put("typhoonDetail", s.typhoonDetail);
            o.put("typhoonUpdated", s.typhoonUpdated);
            o.put("dgpaLevel", s.dgpaLevel);
            o.put("dgpaSummary", s.dgpaSummary);
            o.put("dgpaUpdated", s.dgpaUpdated);
            o.put("dgpaSource", s.dgpaSource);
            o.put("lastError", s.lastError);

            JSONArray arr = new JSONArray();
            for (DayForecast d : s.days) {
                JSONObject dj = new JSONObject();
                dj.put("date", d.date);
                dj.put("weekday", d.weekday);
                dj.put("wmoCode", d.wmoCode);
                dj.put("tMin", d.tMin);
                dj.put("tMax", d.tMax);
                dj.put("rainProb", d.rainProb);
                dj.put("sunrise", d.sunrise);
                dj.put("sunset", d.sunset);
                arr.put(dj);
            }
            o.put("days", arr);
            sp(ctx).edit().putString("snapshot_json", o.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static Snapshot load(Context ctx) {
        Snapshot s = new Snapshot();
        String raw = sp(ctx).getString("snapshot_json", null);
        if (raw == null || raw.isEmpty()) {
            s.cityName = TaiwanRegions.ALL[getManualCityIdx(ctx)].name;
            return s;
        }
        try {
            JSONObject o = new JSONObject(raw);
            s.cityName = o.optString("cityName", TaiwanRegions.ALL[getManualCityIdx(ctx)].name);
            s.locSource = o.optString("locSource", "預設");
            double ct = o.optDouble("curTemp", -999);
            s.curTemp = ct < -100 ? Double.NaN : ct;
            double fl = o.optDouble("feelsLike", -999);
            s.feelsLike = fl < -100 ? Double.NaN : fl;
            s.humidity = o.optInt("humidity", -1);
            double wk = o.optDouble("windKmh", -999);
            s.windKmh = wk < -100 ? Double.NaN : wk;
            s.curWmo = o.optInt("curWmo", -1);
            s.updatedMs = o.optLong("updatedMs", 0);
            s.typhoonActive = o.optBoolean("typhoonActive", false);
            s.typhoonTitle = o.optString("typhoonTitle", "");
            s.typhoonDetail = o.optString("typhoonDetail", "");
            s.typhoonUpdated = o.optString("typhoonUpdated", "");
            s.dgpaLevel = o.optInt("dgpaLevel", 0);
            s.dgpaSummary = o.optString("dgpaSummary", "正常上班上課");
            s.dgpaUpdated = o.optString("dgpaUpdated", "");
            s.dgpaSource = o.optString("dgpaSource", "");
            s.lastError = o.optString("lastError", "");

            JSONArray arr = o.optJSONArray("days");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject dj = arr.getJSONObject(i);
                    DayForecast d = new DayForecast();
                    d.date = dj.optString("date", "");
                    d.weekday = dj.optString("weekday", "");
                    d.wmoCode = dj.optInt("wmoCode", 0);
                    d.tMin = dj.optDouble("tMin", 0);
                    d.tMax = dj.optDouble("tMax", 0);
                    d.rainProb = dj.optInt("rainProb", 0);
                    d.sunrise = dj.optString("sunrise", "--:--");
                    d.sunset = dj.optString("sunset", "--:--");
                    s.days.add(d);
                }
            }
        } catch (Exception ignored) {}
        return s;
    }

    public static String wmoIcon(int code) {
        if (code == 0) return "☀";
        if (code == 1 || code == 2) return "⛅";
        if (code == 3) return "☁";
        if (code == 45 || code == 48) return "🌫";
        if (code >= 51 && code <= 57) return "🌦";
        if (code >= 61 && code <= 67) return "🌧";
        if (code >= 71 && code <= 77) return "❄";
        if (code >= 80 && code <= 82) return "🌧";
        if (code >= 85 && code <= 86) return "❄";
        if (code >= 95) return "⛈";
        return "🌤";
    }

    public static String wmoLabel(int code) {
        switch (code) {
            case 0: return "晴朗";
            case 1: return "大致晴朗";
            case 2: return "多雲時晴";
            case 3: return "陰天";
            case 45:
            case 48: return "起霧";
            case 51:
            case 53:
            case 55: return "毛毛雨";
            case 56:
            case 57: return "凍雨";
            case 61: return "小雨";
            case 63: return "中雨";
            case 65: return "大雨";
            case 66:
            case 67: return "凍雨";
            case 71:
            case 73:
            case 75:
            case 77: return "降雪";
            case 80: return "短暫陣雨";
            case 81: return "陣雨";
            case 82: return "強陣雨";
            case 85:
            case 86: return "陣雪";
            case 95: return "雷陣雨";
            case 96:
            case 99: return "雷雨冰雹";
            default: return "多雲";
        }
    }
}
