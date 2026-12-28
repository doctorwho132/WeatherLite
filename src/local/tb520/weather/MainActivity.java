package local.tb520.weather;

import android.app.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.util.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    static final int REQ_LOC = 520;

    Handler ui = new Handler(Looper.getMainLooper());
    TextView tvCity, tvMeta, tvBigTemp, tvHeroCond, tvHeroDetails;
    TextView tvAlertTitle, tvAlertBody, tvScheduleInfo;
    LinearLayout alertCard, daysBox;
    Button btnRefresh, btnPickCity;
    Switch swAutoLoc;
    boolean ignoreSwitch = false;
    boolean refreshing = false;

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    LinearLayout makeCard(LinearLayout parent, String title, int bgColor, int strokeColor) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setBackground(rounded(bgColor, strokeColor, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        parent.addView(c, lp);
        if (title != null) {
            TextView t = new TextView(this);
            t.setText(title);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextColor(0xFFBAE6FD);
            t.setPadding(0, 0, 0, dp(10));
            c.addView(t);
        }
        return c;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF0B1926);
        getWindow().setNavigationBarColor(0xFF0B1926);

        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(0xFF0B1926);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(36), dp(20), dp(36));
        sc.addView(root);
        setContentView(sc);

        // 1. Hero card
        LinearLayout hero = makeCard(root, null, 0xFF12283C, 0x337DD3FC);
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        hero.addView(topRow);

        LinearLayout cityCol = new LinearLayout(this);
        cityCol.setOrientation(LinearLayout.VERTICAL);
        tvCity = new TextView(this);
        tvCity.setTextSize(26);
        tvCity.setTypeface(Typeface.DEFAULT_BOLD);
        tvCity.setTextColor(0xFFFFFFFF);
        tvCity.setOnClickListener(v -> showCityPicker());
        cityCol.addView(tvCity);

        tvMeta = new TextView(this);
        tvMeta.setTextSize(12);
        tvMeta.setTextColor(0xFF94A3B8);
        cityCol.addView(tvMeta);
        topRow.addView(cityCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnRefresh = new Button(this);
        btnRefresh.setText("↻ 立即更新");
        btnRefresh.setAllCaps(false);
        btnRefresh.setTextColor(0xFFFFFFFF);
        btnRefresh.setBackground(rounded(0xFF0284C7, 0x4438BDF8, 12));
        btnRefresh.setPadding(dp(14), dp(8), dp(14), dp(8));
        btnRefresh.setOnClickListener(v -> doRefresh());
        topRow.addView(btnRefresh);

        LinearLayout tempRow = new LinearLayout(this);
        tempRow.setOrientation(LinearLayout.HORIZONTAL);
        tempRow.setGravity(Gravity.CENTER_VERTICAL);
        tempRow.setPadding(0, dp(10), 0, dp(4));
        hero.addView(tempRow);

        tvBigTemp = new TextView(this);
        tvBigTemp.setText("--°");
        tvBigTemp.setTextSize(54);
        tvBigTemp.setTypeface(Typeface.DEFAULT_BOLD);
        tvBigTemp.setTextColor(0xFFFFFFFF);
        tempRow.addView(tvBigTemp);

        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setPadding(dp(18), 0, 0, 0);
        tvHeroCond = new TextView(this);
        tvHeroCond.setTextSize(18);
        tvHeroCond.setTypeface(Typeface.DEFAULT_BOLD);
        tvHeroCond.setTextColor(0xFFE0F2FE);
        rightCol.addView(tvHeroCond);

        tvHeroDetails = new TextView(this);
        tvHeroDetails.setTextSize(13);
        tvHeroDetails.setTextColor(0xFFBAE6FD);
        tvHeroDetails.setPadding(0, dp(4), 0, 0);
        rightCol.addView(tvHeroDetails);
        tempRow.addView(rightCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // 2. Typhoon & Work/School Suspension alert card
        alertCard = makeCard(root, null, 0xFF112D24, 0x664ADE80);
        tvAlertTitle = new TextView(this);
        tvAlertTitle.setTextSize(16);
        tvAlertTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvAlertTitle.setTextColor(0xFFDCFCE7);
        alertCard.addView(tvAlertTitle);

        tvAlertBody = new TextView(this);
        tvAlertBody.setTextSize(13);
        tvAlertBody.setTextColor(0xFFCBD5E1);
        tvAlertBody.setPadding(0, dp(6), 0, 0);
        tvAlertBody.setLineSpacing(dp(2), 1.05f);
        alertCard.addView(tvAlertBody);

        // 3. 7-Day forecast card (with daily rain probability & sunrise/sunset)
        LinearLayout weekCard = makeCard(root, "未來 7 天預報（降雨機率 · 每日日出日落）", 0xFF102233, 0x2694A3B8);
        daysBox = new LinearLayout(this);
        daysBox.setOrientation(LinearLayout.VERTICAL);
        weekCard.addView(daysBox);

        // 4. Location & Ultra-Low-Power Settings card
        LinearLayout setCard = makeCard(root, "所在地與極致省電排程", 0xFF102233, 0x2694A3B8);
        swAutoLoc = new Switch(this);
        swAutoLoc.setText("自動偵測所在地（僅用 Wi-Fi 粗定位，絕不喚醒 GPS）");
        swAutoLoc.setTextSize(14);
        swAutoLoc.setTextColor(0xFFE2E8F0);
        swAutoLoc.setOnCheckedChangeListener((v, on) -> {
            if (ignoreSwitch) return;
            WeatherStore.setAutoLocate(this, on);
            if (on && checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
            }
            doRefresh();
        });
        setCard.addView(swAutoLoc);

        btnPickCity = new Button(this);
        btnPickCity.setText("手動選擇台灣縣市（22 縣市）");
        btnPickCity.setAllCaps(false);
        btnPickCity.setTextColor(0xFFE0F2FE);
        btnPickCity.setBackground(rounded(0xFF1E3A52, 0x4438BDF8, 10));
        btnPickCity.setOnClickListener(v -> showCityPicker());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        setCard.addView(btnPickCity, clp);

        tvScheduleInfo = new TextView(this);
        tvScheduleInfo.setTextSize(12);
        tvScheduleInfo.setTextColor(0xFF94A3B8);
        tvScheduleInfo.setPadding(0, dp(10), 0, 0);
        tvScheduleInfo.setLineSpacing(dp(2), 1.05f);
        setCard.addView(tvScheduleInfo);

        // Initial render from cache + trigger refresh if stale (>15 min)
        WeatherStore.Snapshot snap = WeatherStore.load(this);
        render(snap);
        WeatherJobService.schedule(this, snap.typhoonActive || snap.dgpaLevel > 0);
        if (snap.updatedMs == 0 || (System.currentTimeMillis() - snap.updatedMs) > 15L * 60L * 1000L) {
            doRefresh();
        }
    }

    void showCityPicker() {
        String[] cities = TaiwanRegions.names();
        new AlertDialog.Builder(this)
                .setTitle("選擇所在縣市（同步比對停班停課）")
                .setItems(cities, (d, which) -> {
                    WeatherStore.setManualCityIdx(this, which);
                    WeatherStore.setAutoLocate(this, false);
                    ignoreSwitch = true;
                    swAutoLoc.setChecked(false);
                    ignoreSwitch = false;
                    doRefresh();
                })
                .show();
    }

    void doRefresh() {
        if (refreshing) return;
        refreshing = true;
        btnRefresh.setText("更新中…");
        btnRefresh.setEnabled(false);
        WeatherJobService.EXEC.execute(() -> {
            WeatherStore.Snapshot s = WeatherFetcher.fetchAll(getApplicationContext());
            ui.post(() -> {
                refreshing = false;
                btnRefresh.setText("↻ 立即更新");
                btnRefresh.setEnabled(true);
                render(s);
            });
        });
    }

    void render(WeatherStore.Snapshot s) {
        ignoreSwitch = true;
        swAutoLoc.setChecked(WeatherStore.isAutoLocate(this));
        ignoreSwitch = false;

        tvCity.setText(s.cityName + " ▾");
        String ts = "尚未更新";
        if (s.updatedMs > 0) {
            SimpleDateFormat sdf = new SimpleDateFormat("MM/dd HH:mm", Locale.ROOT);
            sdf.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
            ts = "更新於 " + sdf.format(new Date(s.updatedMs));
        }
        tvMeta.setText(s.locSource + "  ·  " + ts + (s.lastError.isEmpty() ? "" : "  (" + s.lastError + ")"));

        tvBigTemp.setText(Double.isNaN(s.curTemp) ? "--°" : Math.round(s.curTemp) + "°");
        String cond = (s.curWmo >= 0 ? WeatherStore.wmoIcon(s.curWmo) + " " + WeatherStore.wmoLabel(s.curWmo) : "載入中…");
        if (!s.days.isEmpty()) {
            WeatherStore.DayForecast d0 = s.days.get(0);
            cond += String.format(Locale.ROOT, "   %d° ~ %d°", Math.round(d0.tMin), Math.round(d0.tMax));
            tvHeroDetails.setText(String.format(Locale.ROOT,
                    "體感 %s  ·  濕度 %s  ·  風速 %s\n今日降雨 %d%%   ·   日出 %s   ·   日落 %s",
                    Double.isNaN(s.feelsLike) ? "--" : Math.round(s.feelsLike) + "°",
                    s.humidity < 0 ? "--" : s.humidity + "%",
                    Double.isNaN(s.windKmh) ? "--" : Math.round(s.windKmh) + " km/h",
                    d0.rainProb, d0.sunrise, d0.sunset));
        } else {
            tvHeroDetails.setText("點擊右上角「立即更新」抓取未來 7 天天氣與警報");
        }
        tvHeroCond.setText(cond);

        // Alert Card styling
        if (s.dgpaLevel >= 2) {
            alertCard.setBackground(rounded(0xFF5C1515, 0xFFFCA5A5, 18));
            tvAlertTitle.setTextColor(0xFFFFFFFF);
            tvAlertTitle.setText("🚨 " + s.cityName + " 停班停課通報");
        } else if (s.dgpaLevel == 1 || s.typhoonActive) {
            alertCard.setBackground(rounded(0xFF4B2B08, 0xFFFBBF24, 18));
            tvAlertTitle.setTextColor(0xFFFEF3C7);
            tvAlertTitle.setText(s.typhoonActive
                    ? "🌀 颱風警報生效：" + s.typhoonTitle
                    : "⚠ " + s.cityName + " 停班課異常注意");
        } else {
            alertCard.setBackground(rounded(0xFF102C22, 0x554ADE80, 18));
            tvAlertTitle.setTextColor(0xFFDCFCE7);
            tvAlertTitle.setText("● 目前無颱風警報 · " + s.cityName + " 正常上班上課");
        }

        StringBuilder ab = new StringBuilder();
        ab.append("【停班停課】").append(s.cityName).append("：").append(s.dgpaSummary);
        if (!s.dgpaSource.isEmpty() || !s.dgpaUpdated.isEmpty()) {
            ab.append("（").append(s.dgpaSource);
            if (!s.dgpaUpdated.isEmpty()) ab.append(" ").append(s.dgpaUpdated);
            ab.append("）");
        }
        if (s.typhoonActive) {
            ab.append("\n\n【中央氣象署颱風警報");
            if (!s.typhoonUpdated.isEmpty()) ab.append(" · ").append(s.typhoonUpdated);
            ab.append("】\n").append(s.typhoonDetail);
        } else {
            ab.append("\n【颱風狀態】中央氣象署（NCDR）目前無生效中之海上／陸上颱風警報。");
        }
        tvAlertBody.setText(ab.toString());

        // 7-day rows
        daysBox.removeAllViews();
        for (int i = 0; i < s.days.size(); i++) {
            WeatherStore.DayForecast d = s.days.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(10), dp(4), dp(10));

            TextView colDay = new TextView(this);
            String shortDate = d.date.length() >= 10 ? d.date.substring(5).replace('-', '/') : d.date;
            colDay.setText(d.weekday + "\n" + shortDate);
            colDay.setTextSize(13);
            colDay.setTypeface(i == 0 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            colDay.setTextColor(i == 0 ? 0xFFFFFFFF : 0xFFCBD5E1);
            row.addView(colDay, new LinearLayout.LayoutParams(dp(58), LinearLayout.LayoutParams.WRAP_CONTENT));

            TextView colCond = new TextView(this);
            colCond.setText(WeatherStore.wmoIcon(d.wmoCode) + " " + WeatherStore.wmoLabel(d.wmoCode));
            colCond.setTextSize(13);
            colCond.setTextColor(0xFFE0F2FE);
            row.addView(colCond, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f));

            TextView colRain = new TextView(this);
            colRain.setText("💧 " + d.rainProb + "%");
            colRain.setTextSize(13);
            colRain.setTextColor(d.rainProb >= 50 ? 0xFF38BDF8 : 0xFF94A3B8);
            colRain.setGravity(Gravity.CENTER);
            row.addView(colRain, new LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT));

            TextView colSun = new TextView(this);
            colSun.setText("☀ " + d.sunrise + "  ☾ " + d.sunset);
            colSun.setTextSize(12);
            colSun.setTextColor(0xFFFDE68A);
            colSun.setGravity(Gravity.CENTER);
            row.addView(colSun, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));

            TextView colTemp = new TextView(this);
            colTemp.setText(String.format(Locale.ROOT, "%d° ~ %d°", Math.round(d.tMin), Math.round(d.tMax)));
            colTemp.setTextSize(14);
            colTemp.setTypeface(Typeface.DEFAULT_BOLD);
            colTemp.setTextColor(0xFFFFFFFF);
            colTemp.setGravity(Gravity.END);
            row.addView(colTemp, new LinearLayout.LayoutParams(dp(78), LinearLayout.LayoutParams.WRAP_CONTENT));

            daysBox.addView(row);
            if (i < s.days.size() - 1) {
                View div = new View(this);
                div.setBackgroundColor(0x1A94A3B8);
                daysBox.addView(div, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
            }
        }

        tvScheduleInfo.setText(
                "• 省電架構：背景 0 常駐進程，採 Android 原生 JobScheduler 隨 Doze 批次喚醒。\n"
                        + "• 更新頻率：目前為「" + ((s.typhoonActive || s.dgpaLevel > 0) ? "警報加速模式（每 1 小時）" : "一般省電模式（每 3 小時）") + "」，有網才跑。\n"
                        + "• 桌面小工具：長按桌面 → 小工具 → 搜尋「晴雨天氣」，提供 4×2 精簡與 5×2 五日預報雙樣式，皆內建動態颱風／停班停課警示條。");
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_LOC) doRefresh();
    }
}
