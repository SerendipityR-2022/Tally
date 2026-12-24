package com.example.budgetapp.widget;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.budgetapp.R;
import com.example.budgetapp.database.Transaction;
import com.example.budgetapp.util.DailyBudgetPlan;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public class TodayBudgetWidgetInstrumentedTest {
    @Test public void widgetShowsNetUsageAndTheAdjustedDailyLimit() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        LocalDate today = LocalDate.of(2026, 4, 2);
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        long now = today.atStartOfDay(zone).toInstant().toEpochMilli();
        long yesterday = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        DailyBudgetPlan plan = new DailyBudgetPlan(YearMonth.from(today), today, zone, 3000, true,
                Arrays.asList(new Transaction(yesterday, 0, "餐饮", 390),
                        new Transaction(now, 0, "餐饮", 300), new Transaction(now, 1, "收款", 240)));
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            View view = TodayBudgetWidget.views(context, plan, 2).apply(context, new FrameLayout(context));
            assertEquals(String.format("¥%.2f", 90.0), ((TextView) view.findViewById(R.id.tv_widget_budget_amount)).getText().toString());
            assertEquals(String.format("¥%.2f", 60.0), ((TextView) view.findViewById(R.id.tv_widget_budget_status)).getText().toString());
            ProgressBar progress = view.findViewById(R.id.pb_widget_budget_safe);
            assertEquals(View.VISIBLE, progress.getVisibility());
            assertEquals(67, progress.getProgress());
            assertEquals(View.GONE, view.findViewById(R.id.pb_widget_budget_exceed).getVisibility());
        });
    }
}
