package local.tb520.weather;

import android.content.Context;
import android.content.pm.PackageManager;
import android.location.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;

public final class WeatherFetcher {
    static final int TIMEOUT_MS = 10000;
    static final long TYPHOON_MAX_AGE_MS = 24L * 3600L * 1000L;

    static final class ResolvedLoc {
        double lat;
        double lon;
        String cityName;
        String source;
    }

    public static WeatherStore.Snapshot fetchAll(Context ctx) {
        WeatherStore.Snapshot prev = WeatherStore.load(ctx);
        WeatherStore.Snapshot s = new WeatherStore.Snapshot();
        ResolvedLoc loc = resolveLocation(ctx);
        s.cityName = loc.cityName;
        s.locSource = loc.source;

        StringBuilder err = new StringBuilder();

        // 1. Open-Meteo 7-day weather + sunrise/sunset + rain probability
        try {
            fetchOpenMeteo(loc.lat, loc.lon, s);
        } catch (Exception e) {
            err.append("天氣抓取失敗; ");
            // Preserve previous forecast if network glitch
            s.curTemp = prev.curTemp;
            s.feelsLike = prev.feelsLike;
            s.humidity = prev.humidity;
            s.windKmh = prev.windKmh;
            s.curWmo = prev.curWmo;
            s.days = prev.days;
        }

        // 2. Taiwan CWA Typhoon Warning via NCDR AlertType=5
        try {
            fetchNcdrTyphoon(s);
        } catch (Exception e) {
            s.typhoonActive = prev.typhoonActive;
            s.typhoonTitle = prev.typhoonTitle;
            s.typhoonDetail = prev.typhoonDetail;
            s.typhoonUpdated = prev.typhoonUpdated;
            err.append("颱風查詢逾時; ");
        }

        // 3. Taiwan DGPA Work/School Suspension (direct official HTML + NCDR AlertType=33 fallback)
        try {
            fetchDgpaDirect(s.cityName, s);
        } catch (Exception e) {
            try {
                // Respect NCDR 3-second rate limit before fallback query
                Thread.sleep(3500);
                fetchNcdrSuspensionFallback(s.cityName, s);
            } catch (Exception e2) {
                s.dgpaLevel = prev.dgpaLevel;
                s.dgpaSummary = prev.dgpaSummary;
                s.dgpaUpdated = prev.dgpaUpdated;
                s.dgpaSource = prev.dgpaSource;
                err.append("停班課查詢逾時; ");
            }
        }

        s.updatedMs = System.currentTimeMillis();
        s.lastError = err.toString().trim();
        WeatherStore.save(ctx, s);

        // Refresh all desktop widgets & adjust JobScheduler cadence (1h during typhoon, 3h normal)
        CompactWidgetProvider.updateAll(ctx, s);
        ForecastWidgetProvider.updateAll(ctx, s);
        WeatherJobService.schedule(ctx, s.typhoonActive || s.dgpaLevel > 0);
        return s;
    }

    static ResolvedLoc resolveLocation(Context ctx) {
        ResolvedLoc r = new ResolvedLoc();
        int manualIdx = WeatherStore.getManualCityIdx(ctx);
        TaiwanRegions.Region def = TaiwanRegions.ALL[manualIdx];

        if (!WeatherStore.isAutoLocate(ctx)) {
            r.lat = def.lat;
            r.lon = def.lon;
            r.cityName = def.name;
            r.source = "手動固定";
            return r;
        }

        // Zero-GPS coarse location: only check NETWORK / PASSIVE cached location (never wakes GNSS chip)
        try {
            if (ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED) {
                LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) {
                    Location best = null;
                    for (String prov : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
                        try {
                            Location l = lm.getLastKnownLocation(prov);
                            if (l != null && (best == null || l.getTime() > best.getTime())) {
                                best = l;
                            }
                        } catch (Exception ignored) {}
                    }
                    if (best != null && Math.abs(best.getLatitude()) > 0.1) {
                        r.lat = best.getLatitude();
                        r.lon = best.getLongitude();
                        if (TaiwanRegions.isInTaiwanBounds(r.lat, r.lon)) {
                            int idx = TaiwanRegions.nearestIndex(r.lat, r.lon);
                            r.cityName = TaiwanRegions.ALL[idx].name;
                            r.source = "Wi-Fi 粗定位";
                            return r;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        // Lightweight IP geolocation fallback for Wi-Fi tablet without cached Android location
        try {
            String raw = httpGet("https://ipwho.is/?fields=success,latitude,longitude,region,city", 5000);
            JSONObject jo = new JSONObject(raw);
            if (jo.optBoolean("success", false)) {
                double lat = jo.optDouble("latitude", Double.NaN);
                double lon = jo.optDouble("longitude", Double.NaN);
                if (!Double.isNaN(lat) && !Double.isNaN(lon) && TaiwanRegions.isInTaiwanBounds(lat, lon)) {
                    r.lat = lat;
                    r.lon = lon;
                    int idx = TaiwanRegions.nearestIndex(lat, lon);
                    r.cityName = TaiwanRegions.ALL[idx].name;
                    r.source = "網路定位";
                    return r;
                }
            }
        } catch (Exception ignored) {}

        r.lat = def.lat;
        r.lon = def.lon;
        r.cityName = def.name;
        r.source = "預設縣市";
        return r;
    }

    static String httpGet(String urlStr, int timeoutMs) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("Accept-Encoding", "gzip");
        conn.setRequestProperty("User-Agent", "WeatherLite/1.0 (Android)");
        int code = conn.getResponseCode();
        InputStream raw = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        if (raw == null) throw new IOException("HTTP " + code);
        if ("gzip".equalsIgnoreCase(conn.getContentEncoding())) {
            raw = new GZIPInputStream(raw);
        }
        try (BufferedReader br = new BufferedReader(new InputStreamReader(raw, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int n;
            while ((n = br.read(buf)) != -1) sb.append(buf, 0, n);
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    static void fetchOpenMeteo(double lat, double lon, WeatherStore.Snapshot s) throws Exception {
        String url = String.format(Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max"
                        + "&timezone=Asia%%2FTaipei&forecast_days=7",
                lat, lon);
        JSONObject root = new JSONObject(httpGet(url, TIMEOUT_MS));
        JSONObject cur = root.getJSONObject("current");
        s.curTemp = cur.optDouble("temperature_2m", Double.NaN);
        s.feelsLike = cur.optDouble("apparent_temperature", Double.NaN);
        s.humidity = cur.optInt("relative_humidity_2m", -1);
        s.windKmh = cur.optDouble("wind_speed_10m", Double.NaN);
        s.curWmo = cur.optInt("weather_code", 0);

        JSONObject daily = root.getJSONObject("daily");
        JSONArray dates = daily.getJSONArray("time");
        JSONArray codes = daily.getJSONArray("weather_code");
        JSONArray tMax = daily.getJSONArray("temperature_2m_max");
        JSONArray tMin = daily.getJSONArray("temperature_2m_min");
        JSONArray sr = daily.getJSONArray("sunrise");
        JSONArray ss = daily.getJSONArray("sunset");
        JSONArray pop = daily.getJSONArray("precipitation_probability_max");

        String[] wkNames = {"週日", "週一", "週二", "週三", "週四", "週五", "週六"};
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        df.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Taipei"));

        s.days.clear();
        for (int i = 0; i < dates.length(); i++) {
            WeatherStore.DayForecast d = new WeatherStore.DayForecast();
            d.date = dates.getString(i);
            if (i == 0) {
                d.weekday = "今天";
            } else if (i == 1) {
                d.weekday = "明天";
            } else {
                try {
                    cal.setTime(df.parse(d.date));
                    d.weekday = wkNames[cal.get(Calendar.DAY_OF_WEEK) - 1];
                } catch (Exception e) {
                    d.weekday = d.date.substring(5);
                }
            }
            d.wmoCode = codes.optInt(i, 0);
            d.tMax = tMax.optDouble(i, 0);
            d.tMin = tMin.optDouble(i, 0);
            d.rainProb = pop.isNull(i) ? 0 : pop.optInt(i, 0);
            d.sunrise = extractHHMM(sr.optString(i, ""));
            d.sunset = extractHHMM(ss.optString(i, ""));
            s.days.add(d);
        }
    }

    static String extractHHMM(String iso) {
        int t = iso.indexOf('T');
        if (t >= 0 && iso.length() >= t + 6) return iso.substring(t + 1, t + 6);
        return "--:--";
    }

    static long parseIsoTimeMs(String iso) {
        if (iso == null || iso.length() < 19) return 0;
        try {
            // Normalize +08:00 -> +0800 for SimpleDateFormat
            String norm = iso.trim();
            if (norm.length() >= 25 && norm.charAt(22) == ':') {
                norm = norm.substring(0, 22) + norm.substring(23);
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT);
                return sdf.parse(norm).getTime();
            }
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT);
            sdf.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
            return sdf.parse(norm.substring(0, 19)).getTime();
        } catch (Exception e) {
            return 0;
        }
    }

    static void fetchNcdrTyphoon(WeatherStore.Snapshot s) throws Exception {
        String raw = httpGet("https://alerts.ncdr.nat.gov.tw/JSONAtomFeed.ashx?AlertType=5", TIMEOUT_MS);
        JSONObject root = new JSONObject(raw);
        s.typhoonActive = false;
        s.typhoonTitle = "";
        s.typhoonDetail = "";
        s.typhoonUpdated = "";

        Object entryObj = root.opt("entry");
        if (entryObj == null) return;
        List<JSONObject> entries = new ArrayList<>();
        if (entryObj instanceof JSONArray) {
            JSONArray arr = (JSONArray) entryObj;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject eo = arr.optJSONObject(i);
                if (eo != null) entries.add(eo);
            }
        } else if (entryObj instanceof JSONObject) {
            entries.add((JSONObject) entryObj);
        }

        long now = System.currentTimeMillis();
        for (JSONObject e : entries) {
            String upd = e.optString("updated", "");
            long updMs = parseIsoTimeMs(upd);
            if (updMs <= 0 || (now - updMs) > TYPHOON_MAX_AGE_MS || (updMs - now) > 12L * 3600L * 1000L) {
                continue; // Expired historical entry
            }
            String text = "";
            Object sum = e.opt("summary");
            if (sum instanceof JSONObject) text = ((JSONObject) sum).optString("#text", "");
            else if (sum instanceof String) text = (String) sum;
            text = text.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();

            if (text.contains("解除海上陸上颱風警報") || text.contains("解除海上颱風警報") || text.contains("颱風警報解除")) {
                continue;
            }
            // Strip compact machine prefix before Chinese description
            Matcher m = Pattern.compile("(強烈颱風|中度颱風|輕度颱風|熱帶性低氣壓)").matcher(text);
            String clean = m.find() ? text.substring(m.start()) : text;
            String title = e.optString("title", "颱風警報");
            Matcher nm = Pattern.compile("(強烈颱風|中度颱風|輕度颱風)\\s*([\\u4e00-\\u9fa5]{1,5})").matcher(clean);
            if (nm.find()) {
                title = nm.group(1) + " " + nm.group(2);
            }
            s.typhoonActive = true;
            s.typhoonTitle = title;
            s.typhoonDetail = clean.length() > 360 ? clean.substring(0, 360) + "…" : clean;
            s.typhoonUpdated = upd.length() >= 16 ? upd.substring(5, 16).replace('T', ' ') : upd;
            break;
        }
    }

    static void fetchDgpaDirect(String cityName, WeatherStore.Snapshot s) throws Exception {
        String html = httpGet("https://www.dgpa.gov.tw/typh/daily/nds.html", TIMEOUT_MS);
        s.dgpaSource = "人事行政總處";
        Matcher um = Pattern.compile("更新時間[：:]\\s*([0-9/: ]+)").matcher(html);
        if (um.find()) s.dgpaUpdated = um.group(1).trim();

        if (html.contains("無停班停課訊息") || html.contains("尚未發布")) {
            s.dgpaLevel = 0;
            s.dgpaSummary = "正常上班上課";
            return;
        }

        String normCity = TaiwanRegions.normalize(cityName);
        String shortCity = normCity.length() >= 2 ? normCity.substring(0, 2) : normCity;
        Pattern rowPat = Pattern.compile("<TR[^>]*>(.*?)</TR>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher rm = rowPat.matcher(html);
        while (rm.find()) {
            String row = rm.group(1);
            String plain = TaiwanRegions.normalize(row.replaceAll("<[^>]+>", " ").replaceAll("&nbsp;", " ").replaceAll("\\s+", " ").trim());
            if (plain.contains(normCity) || plain.contains(shortCity)) {
                String info = plain.replace(normCity, "").trim();
                classifySuspension(info, s);
                return;
            }
        }
        s.dgpaLevel = 0;
        s.dgpaSummary = "正常上班上課";
    }

    static void fetchNcdrSuspensionFallback(String cityName, WeatherStore.Snapshot s) throws Exception {
        String raw = httpGet("https://alerts.ncdr.nat.gov.tw/JSONAtomFeed.ashx?AlertType=33", TIMEOUT_MS);
        JSONObject root = new JSONObject(raw);
        s.dgpaSource = "NCDR 民生示警";
        s.dgpaLevel = 0;
        s.dgpaSummary = "正常上班上課";

        Object entryObj = root.opt("entry");
        if (entryObj == null) return;
        List<JSONObject> entries = new ArrayList<>();
        if (entryObj instanceof JSONArray) {
            JSONArray arr = (JSONArray) entryObj;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject eo = arr.optJSONObject(i);
                if (eo != null) entries.add(eo);
            }
        } else if (entryObj instanceof JSONObject) {
            entries.add((JSONObject) entryObj);
        }

        long now = System.currentTimeMillis();
        String normCity = TaiwanRegions.normalize(cityName);
        String shortCity = normCity.length() >= 2 ? normCity.substring(0, 2) : normCity;
        for (JSONObject e : entries) {
            String upd = e.optString("updated", "");
            long updMs = parseIsoTimeMs(upd);
            if (updMs <= 0 || (now - updMs) > 36L * 3600L * 1000L) continue;
            String text = "";
            Object sum = e.opt("summary");
            if (sum instanceof JSONObject) text = ((JSONObject) sum).optString("#text", "");
            else if (sum instanceof String) text = (String) sum;
            String plain = TaiwanRegions.normalize(text.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim());
            if (plain.contains(normCity) || plain.contains(shortCity)) {
                s.dgpaUpdated = upd.length() >= 16 ? upd.substring(5, 16).replace('T', ' ') : upd;
                classifySuspension(plain, s);
                return;
            }
        }
    }

    static void classifySuspension(String info, WeatherStore.Snapshot s) {
        if (info == null || info.isEmpty()) {
            s.dgpaLevel = 0;
            s.dgpaSummary = "正常上班上課";
            return;
        }
        String trimmed = info.length() > 140 ? info.substring(0, 140) + "…" : info;
        if (info.contains("停止上班、停止上課") || info.contains("停班停課")) {
            s.dgpaLevel = 2;
            s.dgpaSummary = trimmed;
        } else if (info.contains("停止上課") || info.contains("停止上班")) {
            s.dgpaLevel = 1;
            s.dgpaSummary = trimmed;
        } else if (info.contains("照常上班、照常上課") || info.contains("尚未列入警戒區")) {
            s.dgpaLevel = 0;
            s.dgpaSummary = "正常上班上課";
        } else {
            s.dgpaLevel = 1;
            s.dgpaSummary = trimmed;
        }
    }
}
