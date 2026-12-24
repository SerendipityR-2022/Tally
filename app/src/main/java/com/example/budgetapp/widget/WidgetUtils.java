package com.example.budgetapp.widget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

public class WidgetUtils {
    public static void updateBudgetWidget(Context context) {
        updateWidgets(context, TodayBudgetWidget.class);
    }

    public static void updateAllWidgets(Context context) {
        updateWidgets(context, TodaySummaryWidget.class, MonthSummaryWidget.class, CombinedSummaryWidget.class,
                OvertimeSummaryWidget.class, TodayBudgetWidget.class, WeeklySummaryWidget.class);
    }

    private static void updateWidgets(Context context, Class<?>... widgetClasses) {
        try {
            for (Class<?> cls : widgetClasses) {
                Intent intent = new Intent(context, cls);
                intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
                int[] ids = AppWidgetManager.getInstance(context).getAppWidgetIds(
                        new ComponentName(context, cls));
                if (ids.length == 0) continue;
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
                context.sendBroadcast(intent);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
