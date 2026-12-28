package local.tb520.weather;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.*;

public class CompactWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_REFRESH = "local.tb520.weather.ACTION_REFRESH";

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        WeatherStore.Snapshot s = WeatherStore.load(ctx);
        for (int id : ids) {
            mgr.updateAppWidget(id, buildViews(ctx, s));
        }
        WeatherJobService.schedule(ctx, s.typhoonActive || s.dgpaLevel > 0);
        if (s.updatedMs == 0 || (System.currentTimeMillis() - s.updatedMs) > 30L * 60L * 1000L) {
            triggerAsyncRefresh(ctx, goAsync());
        }
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (ACTION_REFRESH.equals(intent.getAction())) {
            triggerAsyncRefresh(ctx, goAsync());
        }
    }

    static void triggerAsyncRefresh(Context ctx, PendingResult pr) {
        WeatherJobService.EXEC.execute(() -> {
            try {
                WeatherFetcher.fetchAll(ctx.getApplicationContext());
            } catch (Exception ignored) {
            } finally {
                if (pr != null) pr.finish();
            }
        });
    }

    public static void updateAll(Context ctx, WeatherStore.Snapshot s) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, CompactWidgetProvider.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews rv = buildViews(ctx, s);
        for (int id : ids) mgr.updateAppWidget(id, rv);
    }

    static String formatUpdateTime(long ms) {
        if (ms <= 0) return "未更新";
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.ROOT);
        sdf.setTimeZone(TimeZone.getTimeZone("Asia/Taipei"));
        return sdf.format(new Date(ms));
    }

    static void bindAlertBar(RemoteViews rv, WeatherStore.Snapshot s) {
        if (s.dgpaLevel >= 2) {
            rv.setInt(R.id.tv_alert, "setBackgroundResource", R.drawable.bg_alert_danger);
            rv.setTextColor(R.id.tv_alert, 0xFFFFFFFF);
            rv.setTextViewText(R.id.tv_alert, "🚨 " + s.cityName + " 停班停課：" + s.dgpaSummary);
        } else if (s.dgpaLevel == 1) {
            rv.setInt(R.id.tv_alert, "setBackgroundResource", R.drawable.bg_alert_warn);
            rv.setTextColor(R.id.tv_alert, 0xFFFEF3C7);
            rv.setTextViewText(R.id.tv_alert, "⚠ " + s.cityName + "：" + s.dgpaSummary);
        } else if (s.typhoonActive) {
            rv.setInt(R.id.tv_alert, "setBackgroundResource", R.drawable.bg_alert_warn);
            rv.setTextColor(R.id.tv_alert, 0xFFFEF3C7);
            rv.setTextViewText(R.id.tv_alert, "🌀 颱風警報：" + s.typhoonTitle + " · 目前正常上班上課");
        } else {
            rv.setInt(R.id.tv_alert, "setBackgroundResource", R.drawable.bg_alert_ok);
            rv.setTextColor(R.id.tv_alert, 0xFFDCFCE7);
            rv.setTextViewText(R.id.tv_alert, "● 無颱風警報 · " + s.cityName + " 正常上班上課");
        }
    }

    static RemoteViews buildViews(Context ctx, WeatherStore.Snapshot s) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_compact);
        rv.setTextViewText(R.id.tv_city, s.cityName + "  ·  " + formatUpdateTime(s.updatedMs));

        if (!Double.isNaN(s.curTemp)) {
            rv.setTextViewText(R.id.tv_temp, Math.round(s.curTemp) + "°");
        } else {
            rv.setTextViewText(R.id.tv_temp, "--°");
        }

        String cond = (s.curWmo >= 0 ? WeatherStore.wmoIcon(s.curWmo) + " " + WeatherStore.wmoLabel(s.curWmo) : "點擊更新天氣");
        if (!s.days.isEmpty()) {
            WeatherStore.DayForecast d0 = s.days.get(0);
            cond += String.format(Locale.ROOT, "  %d°~%d°", Math.round(d0.tMin), Math.round(d0.tMax));
            rv.setTextViewText(R.id.tv_sun_rain,
                    String.format(Locale.ROOT, "💧 %d%%   ☀ %s   ☾ %s", d0.rainProb, d0.sunrise, d0.sunset));
        } else {
            rv.setTextViewText(R.id.tv_sun_rain, "💧 --%   ☀ --:--   ☾ --:--");
        }
        rv.setTextViewText(R.id.tv_cond, cond);
        bindAlertBar(rv, s);

        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(ctx, 101, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_root, openPi);

        Intent refIntent = new Intent(ctx, CompactWidgetProvider.class);
        refIntent.setAction(ACTION_REFRESH);
        PendingIntent refPi = PendingIntent.getBroadcast(ctx, 102, refIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.btn_refresh, refPi);
        return rv;
    }
}
