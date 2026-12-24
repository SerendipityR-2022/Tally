package com.example.budgetapp.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.RemoteViews;
import androidx.core.content.ContextCompat;
import com.example.budgetapp.MainActivity;
import com.example.budgetapp.R;
import com.example.budgetapp.database.AppDatabase;
import com.example.budgetapp.util.DailyBudgetPlan;
import com.example.budgetapp.util.MonthlyBudgetHistory;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TodayBudgetWidget extends AppWidgetProvider {
    private static final ExecutorService UPDATES = Executors.newSingleThreadExecutor();

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (appWidgetIds.length == 0) return;
        final PendingResult pendingResult = goAsync();
        UPDATES.execute(() -> {
            try {
                AppDatabase db = AppDatabase.getDatabase(context.getApplicationContext());
                SharedPreferences prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE);
                ZoneId zone = ZoneId.systemDefault();
                LocalDate today = LocalDate.now(zone);
                YearMonth month = YearMonth.from(today);
                boolean dynamic = prefs.getBoolean(DailyBudgetPlan.PREF_DYNAMIC, false);
                // 只有动态额度需要回看本月之前各天的账单。
                long start = (dynamic ? month.atDay(1) : today).atStartOfDay(zone).toInstant().toEpochMilli();
                long end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
                DailyBudgetPlan plan = new DailyBudgetPlan(month, today, zone,
                        MonthlyBudgetHistory.configuredAmount(context, month), dynamic,
                        db.transactionDao().getTransactionsByRange(start, end - 1));
                appWidgetManager.updateAppWidget(appWidgetIds, views(context, plan, today.getDayOfMonth()));
            } finally {
                if (pendingResult != null) pendingResult.finish();
            }
        });
    }

    static RemoteViews views(Context context, DailyBudgetPlan plan, int day) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_today_budget);
        boolean exceeded = plan.isOverBudget(day);
        views.setTextViewText(R.id.tv_widget_budget_amount, String.format("¥%.2f", plan.limitOn(day)));
        views.setTextViewText(R.id.tv_widget_budget_status, String.format("¥%.2f", plan.usageOn(day)));
        views.setTextColor(R.id.tv_widget_budget_status, ContextCompat.getColor(context,
                exceeded ? R.color.income_red : R.color.expense_green));
        views.setViewVisibility(R.id.pb_widget_budget_safe, exceeded ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.pb_widget_budget_exceed, exceeded ? View.VISIBLE : View.GONE);
        views.setProgressBar(exceeded ? R.id.pb_widget_budget_exceed : R.id.pb_widget_budget_safe,
                100, plan.progressOn(day), false);
        Intent intent = new Intent(context, MainActivity.class);
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return views;
    }
}
