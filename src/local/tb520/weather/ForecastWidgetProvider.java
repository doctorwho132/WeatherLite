package local.tb520.weather;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import java.util.Locale;

public class ForecastWidgetProvider extends AppWidgetProvider {
    static final int[] DAY_IDS = {R.id.tv_d0, R.id.tv_d1, R.id.tv_d2, R.id.tv_d3, R.id.tv_d4};

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        WeatherStore.Snapshot s = WeatherStore.load(ctx);
        for (int id : ids) {
            mgr.updateAppWidget(id, buildViews(ctx, s));
        }
        WeatherJobService.schedule(ctx, s.typhoonActive || s.dgpaLevel > 0);
        if (s.updatedMs == 0 || (System.currentTimeMillis() - s.updatedMs) > 30L * 60L * 1000L) {
            CompactWidgetProvider.triggerAsyncRefresh(ctx, goAsync());
        }
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (CompactWidgetProvider.ACTION_REFRESH.equals(intent.getAction())) {
            CompactWidgetProvider.triggerAsyncRefresh(ctx, goAsync());
        }
    }

    public static void updateAll(Context ctx, WeatherStore.Snapshot s) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, ForecastWidgetProvider.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews rv = buildViews(ctx, s);
        for (int id : ids) mgr.updateAppWidget(id, rv);
    }

    static RemoteViews buildViews(Context ctx, WeatherStore.Snapshot s) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_forecast);
        rv.setTextViewText(R.id.tv_city, s.cityName);

        String nowStr = (Double.isNaN(s.curTemp) ? "--°" : Math.round(s.curTemp) + "°");
        if (!s.days.isEmpty()) {
            WeatherStore.DayForecast d0 = s.days.get(0);
            nowStr += String.format(Locale.ROOT, " %s  ·  💧%d%%  ·  ☀%s / ☾%s  ·  %s",
                    WeatherStore.wmoLabel(s.curWmo), d0.rainProb, d0.sunrise, d0.sunset,
                    CompactWidgetProvider.formatUpdateTime(s.updatedMs));
        } else {
            nowStr += "  ·  點擊刷新";
        }
        rv.setTextViewText(R.id.tv_now_inline, nowStr);

        for (int i = 0; i < DAY_IDS.length; i++) {
            if (i < s.days.size()) {
                WeatherStore.DayForecast d = s.days.get(i);
                String cell = String.format(Locale.ROOT, "%s\n%s %d%%\n%d°/%d°",
                        d.weekday, WeatherStore.wmoIcon(d.wmoCode), d.rainProb,
                        Math.round(d.tMin), Math.round(d.tMax));
                rv.setTextViewText(DAY_IDS[i], cell);
            } else {
                rv.setTextViewText(DAY_IDS[i], "--\n--\n--/--");
            }
        }

        CompactWidgetProvider.bindAlertBar(rv, s);

        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(ctx, 201, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_root, openPi);

        Intent refIntent = new Intent(ctx, ForecastWidgetProvider.class);
        refIntent.setAction(CompactWidgetProvider.ACTION_REFRESH);
        PendingIntent refPi = PendingIntent.getBroadcast(ctx, 202, refIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.btn_refresh, refPi);
        return rv;
    }
}
