package com.example.budgetapp.util;

import com.example.budgetapp.database.Transaction;

import org.junit.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;

import static org.junit.Assert.*;

public class DailyBudgetPlanTest {
    private static final YearMonth APRIL = YearMonth.of(2026, 4);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final double CENT_FRACTION = 0.00001;

    @Test public void splitBillReceiptsReduceBudgetUsageRegardlessOfEntryOrder() {
        Transaction dinner = expense(2, 200);
        Transaction firstShare = income(2, 80);
        Transaction secondShare = income(2, 80);
        for (boolean dynamic : new boolean[]{false, true}) {
            DailyBudgetPlan before = plan(dynamic, dinner);
            assertTrue(before.isOverBudget(2));
            DailyBudgetPlan after = plan(dynamic, secondShare, dinner, firstShare);
            assertEquals(40, after.usageOn(2), CENT_FRACTION);
            assertFalse(after.isOverBudget(2));
            assertEquals(dynamic ? 77 : 80, after.progressOn(2));
            assertEquals(before.limitOn(2), after.limitOn(2), CENT_FRACTION);
            assertEquals(40, after.knownExpenseOn(2), CENT_FRACTION);
            assertEquals(1460, after.remainingAfterKnownExpenses(), CENT_FRACTION);
            assertEquals(dynamic ? 1460.0 / 28 : 50, after.limitOn(3), CENT_FRACTION);
            assertEquals(1460.0 / 27, after.futureDailyBudget(), CENT_FRACTION);
        }
    }

    @Test public void surplusIncomeNeverOffsetsAnotherDayOrIncreasesTheMonthlyBudget() {
        Transaction salary = income(2, 5000);
        salary.category = "薪资";
        DailyBudgetPlan plan = plan(true, expense(1, 70), expense(2, 200), salary, income(3, 30));
        assertEquals(70, plan.usageOn(1), CENT_FRACTION);
        assertTrue(plan.isOverBudget(1));
        assertEquals(0, plan.usageOn(2), 0);
        assertEquals(0, plan.progressOn(2));
        assertEquals(0, plan.knownExpenseOn(3), 0);
        assertEquals(1430, plan.remainingAfterKnownExpenses(), CENT_FRACTION);
        assertEquals(1430.0 / 28, plan.limitOn(3), CENT_FRACTION);
    }

    @Test public void onlyEligibleSettledReceiptsOffsetTheBudget() {
        Transaction excluded = income(3, 100);
        excluded.excludeFromBudget = true;
        Transaction transfer = income(3, 100);
        transfer.category = "资产互转";
        Transaction transferType = income(3, 100);
        transferType.type = 2;
        Transaction overtime = income(3, 100);
        overtime.category = "加班";
        Transaction pending = income(3, 30);
        pending.isSettled = false;
        DailyBudgetPlan plan = plan(true, expense(3, 300), income(3, 240), excluded,
                transfer, transferType, overtime, pending, expense(4, 100), income(4, 60));
        assertEquals(60, plan.usageOn(3), CENT_FRACTION);
        assertEquals(100, plan.reservedOn(4), CENT_FRACTION);
        assertEquals(1340, plan.remainingAfterKnownExpenses(), CENT_FRACTION);
        pending.isSettled = true;
        assertEquals(30, plan(true, expense(3, 60), pending).usageOn(3), CENT_FRACTION);
    }

    @Test public void nettingKeepsCentsAndStopsAtTheLocalMidnightBoundary() {
        Transaction lateReceipt = income(2, 0.1);
        lateReceipt.date = midnight(APRIL.atDay(3)) - 1;
        DailyBudgetPlan plan = plan(false, expense(2, 50.30), lateReceipt, income(2, 0.2), income(3, 50));
        assertEquals(50, plan.usageOn(2), 0);
        assertEquals(100, plan.progressOn(2));
        assertFalse(plan.isOverBudget(2));
        assertEquals(1450, plan.remainingAfterKnownExpenses(), 0);
    }

    @Test public void aReceiptOffsetsSettledAndReservedSpendingOnlyOnce() {
        Transaction pending = pendingExpense(3, 70);
        DailyBudgetPlan before = plan(true, expense(3, 30), income(3, 60), pending);
        assertEquals(0, before.usageOn(3), 0);
        assertEquals(40, before.reservedOn(3), 0);
        assertEquals(1460, before.remainingAfterKnownExpenses(), CENT_FRACTION);
        pending.isSettled = true;
        DailyBudgetPlan after = plan(true, expense(3, 30), income(3, 60), pending);
        assertEquals(40, after.usageOn(3), 0);
        assertEquals(0, after.reservedOn(3), 0);
        assertEquals(before.futureDailyBudget(), after.futureDailyBudget(), 0);
    }

    @Test public void allocatingTheMonthlyBudgetUsesOnlySpendingBeforeEachHistoricalDay() {
        DailyBudgetPlan plan = plan(true, expense(1, 30), expense(2, 50));
        assertEquals(30.00, plan.spendingOn(1), CENT_FRACTION);
        assertEquals(50.00, plan.limitOn(1), CENT_FRACTION);
        assertEquals(50.00, plan.spendingOn(2), CENT_FRACTION);
        assertEquals(50.689655, plan.limitOn(2), CENT_FRACTION);
        assertEquals(50.714286, plan.limitOn(3), CENT_FRACTION);
        assertEquals(52.592593, plan.limitOn(4), CENT_FRACTION);
        assertEquals(plan.limitOn(4), plan.limitOn(30), 0);
    }

    @Test public void todaysSpendingChangesTheFutureForecastWithoutChangingTodaysLimit() {
        DailyBudgetPlan plan = plan(true, expense(3, 20), expense(2, 50), expense(1, 30));
        assertEquals(20.00, plan.spendingOn(3), CENT_FRACTION);
        assertEquals(50.714286, plan.limitOn(3), CENT_FRACTION);
        assertEquals(51.851852, plan.limitOn(4), CENT_FRACTION);
        assertEquals(plan.limitOn(4), plan.limitOn(7), 0);
        assertEquals(plan.limitOn(4), plan.limitOn(30), 0);
    }

    @Test public void futureBudgetReservesDatedBillsAndPendingRecurringExpenses() {
        Transaction nextMonth = new Transaction(midnight(APRIL.plusMonths(1).atDay(1)), 0, "购物", 900);
        Transaction excluded = expense(15, 400);
        excluded.excludeFromBudget = true;
        DailyBudgetPlan plan = plan(true, expense(1, 30), expense(2, 50), expense(3, 20),
                expense(7, 260), pendingExpense(18, 90), nextMonth, excluded);

        assertEquals(50.714286, plan.limitOn(3), CENT_FRACTION);
        assertFalse(plan.isForecastDay(3));
        assertEquals(1050.00, plan.remainingAfterKnownExpenses(), CENT_FRACTION);
        assertEquals(38.888889, plan.futureDailyBudget(), CENT_FRACTION);
        assertEquals(plan.futureDailyBudget(), plan.limitOn(4), 0);
        assertEquals(plan.futureDailyBudget(), plan.limitOn(18), 0);
        assertEquals(plan.futureDailyBudget(), plan.limitOn(30), 0);
        assertEquals(260.00, plan.reservedOn(7), CENT_FRACTION);
        assertEquals(90.00, plan.reservedOn(18), CENT_FRACTION);
        assertEquals(0.00, plan.spendingOn(7), CENT_FRACTION);
        assertTrue(plan.isForecastDay(7));
        assertEquals(260.00, plan.usageOn(7), CENT_FRACTION);
        assertTrue(plan.isOverBudget(7));
        assertEquals(0.00, plan.usageOn(4), CENT_FRACTION);
        assertFalse(plan.isOverBudget(4));
    }

    @Test public void settlementMovesAPendingExpenseToSpendingWithoutDeductingItAgain() {
        Transaction pending = pendingExpense(3, 70);
        DailyBudgetPlan before = plan(true, expense(1, 30), pending);
        pending.isSettled = true;
        DailyBudgetPlan after = plan(true, expense(1, 30), pending);

        assertEquals(70.00, before.reservedOn(3), CENT_FRACTION);
        assertEquals(0.00, before.spendingOn(3), CENT_FRACTION);
        assertEquals(0.00, after.reservedOn(3), CENT_FRACTION);
        assertEquals(70.00, after.spendingOn(3), CENT_FRACTION);
        assertEquals(1400.00, after.remainingAfterKnownExpenses(), CENT_FRACTION);
        assertEquals(before.futureDailyBudget(), after.futureDailyBudget(), 0);
        assertEquals(before.limitOn(3), after.limitOn(3), 0);
    }

    @Test public void aClosedMonthsBalanceMatchesItsLastDayBudgetSummary() {
        Transaction excluded = expense(25, 90);
        excluded.excludeFromBudget = true;
        Transaction transfer = expense(28, 40);
        transfer.category = "资产互转";
        java.util.List<Transaction> bills = Arrays.asList(expense(1, 50), expense(30, 30),
                pendingExpense(30, 20), excluded, transfer, income(29, 100), income(30, 20));

        DailyBudgetPlan closing = new DailyBudgetPlan(APRIL, APRIL.atEndOfMonth(), ZONE, 1500, true, bills);
        DailyBudgetPlan history = new DailyBudgetPlan(APRIL, APRIL.plusMonths(1).atDay(1), ZONE, 1500, false, bills);
        assertEquals(1420, history.remainingAfterKnownExpenses(), CENT_FRACTION);
        assertEquals(closing.remainingAfterKnownExpenses(), history.remainingAfterKnownExpenses(), 0);
        assertEquals(30, history.knownExpenseOn(30), CENT_FRACTION);
        assertEquals(0, history.knownExpenseOn(25), CENT_FRACTION);
    }

    @Test public void onlySettledBudgetTransactionsInTheSelectedMonthCountAsHistoricalUsage() {
        Transaction excluded = expense(1, 90);
        excluded.excludeFromBudget = true;
        Transaction pending = expense(1, 60);
        pending.isSettled = false;
        Transaction transfer = expense(1, 40);
        transfer.category = "资产互转";
        Transaction income = income(1, 10);
        Transaction previousMonth = new Transaction(midnight(APRIL.atDay(1)) - 1, 0, "餐饮", 70);

        DailyBudgetPlan plan = plan(true, excluded, pending, transfer, income, previousMonth, expense(1, 30));
        assertEquals(20.00, plan.spendingOn(1), CENT_FRACTION);
        assertEquals(1480.0 / 29, plan.limitOn(2), CENT_FRACTION);
        assertFalse(plan.isOverBudget(1));
    }

    @Test public void clampsAnExhaustedBudgetAndHandlesTheEndOfALeapMonth() {
        YearMonth february = YearMonth.of(2024, 2);
        Transaction first = new Transaction(midnight(february.atDay(1)), 0, "餐饮", 290);
        Transaction last = new Transaction(midnight(february.atEndOfMonth()), 0, "交通", 1);
        DailyBudgetPlan plan = new DailyBudgetPlan(february, LocalDate.of(2024, 3, 1), ZONE, 290, true,
                Arrays.asList(first, last));
        assertEquals(10.00, plan.limitOn(1), CENT_FRACTION);
        assertEquals(0.00, plan.limitOn(2), CENT_FRACTION);
        assertFalse(plan.isOverBudget(2));
        assertEquals(0.00, plan.limitOn(29), CENT_FRACTION);
        assertTrue(plan.isOverBudget(29));
    }

    @Test public void fixedModeKeepsTheOriginalDailyLimitEvenWithUpcomingBills() {
        DailyBudgetPlan fixed = plan(false, expense(1, 30), expense(2, 50.50), expense(7, 80), pendingExpense(8, 30));
        assertEquals(50.00, fixed.limitOn(2), CENT_FRACTION);
        assertEquals(50.00, fixed.limitOn(30), CENT_FRACTION);
        assertTrue(fixed.isOverBudget(2));
        assertFalse(fixed.isForecastDay(7));
        assertEquals(80.00, fixed.spendingOn(7), CENT_FRACTION);
    }

    @Test public void aWholeFutureMonthSharesItsBudgetAfterReservations() {
        DailyBudgetPlan future = new DailyBudgetPlan(APRIL, LocalDate.of(2026, 3, 31), ZONE, 1500, true,
                Arrays.asList(expense(1, 100), pendingExpense(5, 30)));
        assertEquals(45.666667, future.limitOn(1), CENT_FRACTION);
        assertEquals(45.666667, future.limitOn(30), CENT_FRACTION);
    }

    @Test public void forecastCannotBeNegativeAndIsZeroOnTheLastDay() {
        DailyBudgetPlan exhausted = plan(true, expense(2, 100), pendingExpense(30, 1500));
        assertEquals(-100.00, exhausted.remainingAfterKnownExpenses(), CENT_FRACTION);
        assertEquals(0.00, exhausted.limitOn(4), CENT_FRACTION);

        DailyBudgetPlan lastDay = new DailyBudgetPlan(APRIL, APRIL.atEndOfMonth(), ZONE, 1500, true,
                Arrays.asList(expense(30, 100), pendingExpense(30, 40)));
        assertEquals(1360.00, lastDay.remainingAfterKnownExpenses(), CENT_FRACTION);
        assertEquals(0.00, lastDay.futureDailyBudget(), CENT_FRACTION);
        assertFalse(lastDay.isForecastDay(30));
    }

    private static DailyBudgetPlan plan(boolean dynamic, Transaction... transactions) {
        return new DailyBudgetPlan(APRIL, APRIL.atDay(3), ZONE, 1500, dynamic, Arrays.asList(transactions));
    }

    private static Transaction expense(int day, double amount) {
        return new Transaction(midnight(APRIL.atDay(day)), 0, "餐饮", amount);
    }

    private static Transaction income(int day, double amount) {
        return new Transaction(midnight(APRIL.atDay(day)), 1, "收款", amount);
    }

    private static Transaction pendingExpense(int day, double amount) {
        Transaction expense = expense(day, amount);
        expense.isSettled = false;
        expense.recurringRuleId = 42;
        expense.scheduledExecuteTime = expense.date;
        return expense;
    }

    private static long midnight(LocalDate date) { return date.atStartOfDay(ZONE).toInstant().toEpochMilli(); }
}
