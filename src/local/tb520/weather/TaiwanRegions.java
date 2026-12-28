package local.tb520.weather;

public final class TaiwanRegions {
    public static final class Region {
        public final String name;
        public final double lat;
        public final double lon;
        Region(String name, double lat, double lon) {
            this.name = name;
            this.lat = lat;
            this.lon = lon;
        }
    }

    public static final Region[] ALL = {
        new Region("臺北市", 25.0330, 121.5654),
        new Region("新北市", 25.0120, 121.4657),
        new Region("基隆市", 25.1276, 121.7392),
        new Region("桃園市", 24.9936, 121.3010),
        new Region("新竹市", 24.8138, 120.9675),
        new Region("新竹縣", 24.8387, 121.0177),
        new Region("苗栗縣", 24.5602, 120.8214),
        new Region("臺中市", 24.1477, 120.6736),
        new Region("彰化縣", 24.0518, 120.5161),
        new Region("南投縣", 23.9609, 120.9719),
        new Region("雲林縣", 23.7092, 120.4313),
        new Region("嘉義市", 23.4801, 120.4491),
        new Region("嘉義縣", 23.4518, 120.2555),
        new Region("臺南市", 22.9997, 120.2270),
        new Region("高雄市", 22.6273, 120.3014),
        new Region("屏東縣", 22.5519, 120.5488),
        new Region("宜蘭縣", 24.7021, 121.7377),
        new Region("花蓮縣", 23.9872, 121.6016),
        new Region("臺東縣", 22.7583, 121.1444),
        new Region("澎湖縣", 23.5712, 119.5793),
        new Region("金門縣", 24.4493, 118.3767),
        new Region("連江縣", 26.1505, 119.9499)
    };

    public static String[] names() {
        String[] out = new String[ALL.length];
        for (int i = 0; i < ALL.length; i++) out[i] = ALL[i].name;
        return out;
    }

    public static String normalize(String s) {
        if (s == null) return "";
        return s.replace('台', '臺').trim();
    }

    public static int findByName(String raw) {
        if (raw == null || raw.isEmpty()) return -1;
        String n = normalize(raw);
        for (int i = 0; i < ALL.length; i++) {
            String key = ALL[i].name;
            String shortKey = key.substring(0, 2);
            if (n.contains(key) || n.contains(shortKey)) return i;
        }
        return -1;
    }

    public static int nearestIndex(double lat, double lon) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < ALL.length; i++) {
            double dLat = ALL[i].lat - lat;
            double dLon = (ALL[i].lon - lon) * 0.91;
            double d = dLat * dLat + dLon * dLon;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    public static boolean isInTaiwanBounds(double lat, double lon) {
        return lat >= 21.5 && lat <= 26.6 && lon >= 118.0 && lon <= 122.5;
    }
}
