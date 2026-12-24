package com.example.budgetapp.util;

import com.example.budgetapp.database.Transaction;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/** Budget usage is netted per local calendar day. Surplus income never carries over. */
public final class DailyBudgetPlan {
    public static final String PREF_DYNAMIC = "dynamic_daily_budget";

    private final YearMonth month;
    private final LocalDate today;
    private final boolean dynamic;
    private final int elapsedDays;
    private final double[] spending;
    private final double[] reserved;
    private final double[] knownByDay;
    private final double[] limits;
    private final double remainingAfterKnownExpenses;
    private final double futureDailyBudget;

    public DailyBudgetPlan(YearMonth month, LocalDate today, ZoneId zone, double monthlyBudget,
            boolean dynamic, List<Transaction> transactions) {
        this.month = month;
        this.today = today;
        this.dynamic = dynamic;
        int numDays = month.lengthOfMonth();
        YearMonth present = YearMonth.from(today);
        elapsedDays = month.isBefore(present) ? numDays : month.equals(present) ? today.getDayOfMonth() : 0;
        spending = new double[numDays];
        reserved = new double[numDays];
        knownByDay = new double[numDays];
        limits = new double[numDays];

        long start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long[] settled = new long[numDays];
        long[] pending = new long[numDays];
        for (Transaction tx : transactions) {
            if (tx.date < start || tx.date >= end || !countsTowardsBudget(tx)) continue;
            int index = Instant.ofEpochMilli(tx.date).atZone(zone).getDayOfMonth() - 1;
            long cents = Math.round(tx.amount * 100);
            if (tx.type == 0) {
                if (tx.isSettled) settled[index] += cents;
                else pending[index] += cents;
            } else if (index < elapsedDays) {
                // Match the calendar balance. Future receipts and overtime estimates are not available cash.
                settled[index] -= cents;
            }
        }
        long knownCents = 0;
        for (int i = 0; i < numDays; i++) {
            // Net only after reading the whole day, independent of entry order. A receipt can offset
            // a pending bill on the same day once, even when the bill later becomes settled.
            long used = Math.max(0L, settled[i]);
            long known = Math.max(0L, settled[i] + pending[i]);
            knownByDay[i] = known / 100.0;
            spending[i] = dynamic && i >= elapsedDays ? 0 : used / 100.0;
            reserved[i] = (i >= elapsedDays ? known : known - used) / 100.0;
            knownCents += known;
        }
        remainingAfterKnownExpenses = monthlyBudget - knownCents / 100.0;
        int futureDays = numDays - elapsedDays;
        futureDailyBudget = futureDays > 0 ? Math.max(0, remainingAfterKnownExpenses) / futureDays : 0;

        if (dynamic) {
            double spentBefore = 0;
            for (int i = 0; i < elapsedDays; i++) {
                limits[i] = Math.max(0, monthlyBudget - spentBefore) / (numDays - i);
                spentBefore += spending[i];
            }
            Arrays.fill(limits, elapsedDays, numDays, futureDailyBudget);
        } else {
            Arrays.fill(limits, monthlyBudget / numDays);
        }
    }

    public boolean isFor(YearMonth month, LocalDate today) {
        return this.month.equals(month) && this.today.equals(today);
    }

    public static boolean countsTowardsBudget(Transaction tx) {
        if (tx.excludeFromBudget || "资产互转".equals(tx.category)) return false;
        return tx.type == 0 || (tx.type == 1 && tx.isSettled && !"加班".equals(tx.category));
    }

    public double knownExpenseOn(int day) { return knownByDay[day - 1]; }

    public double spendingOn(int day) { return spending[day - 1]; }

    public boolean isForecastDay(int day) { return dynamic && day > elapsedDays; }

    public double reservedOn(int day) { return reserved[day - 1]; }

    /** Card usage is planned spending on forecast dates and recorded spending otherwise. */
    public double usageOn(int day) { return isForecastDay(day) ? reservedOn(day) : spendingOn(day); }

    public double limitOn(int day) { return limits[day - 1]; }

    public double remainingAfterKnownExpenses() { return remainingAfterKnownExpenses; }

    public double futureDailyBudget() { return futureDailyBudget; }

    public int progressOn(int day) {
        double limit = limitOn(day);
        if (limit <= 0) return isOverBudget(day) ? 100 : 0;
        return (int) Math.round(Math.min(100, 100 * usageOn(day) / limit));
    }

    public boolean isOverBudget(int day) {
        // Use the same cent precision shown on the budget card.
        return Math.round(usageOn(day) * 100) > Math.round(limitOn(day) * 100);
    }
}
