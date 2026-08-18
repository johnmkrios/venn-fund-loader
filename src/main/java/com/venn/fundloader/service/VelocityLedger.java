package com.venn.fundloader.service;

import com.venn.fundloader.domain.CustomerWindow;
import com.venn.fundloader.domain.FundLoad;
import com.venn.fundloader.domain.LoadDecision;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
public class VelocityLedger {
    private static final BigDecimal DAILY_CEILING = new BigDecimal("5000.00");
    private static final BigDecimal WEEKLY_CEILING = new BigDecimal("20000.00");
    private static final int DAILY_LOAD_CEILING = 3;

    private final JdbcTemplate jdbc;

    public VelocityLedger(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public LoadDecision review(FundLoad load) {
        if (alreadySeen(load)) {
            return null;
        }

        LocalDate day = load.occurredAt().atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate weekStart = day.with(DayOfWeek.MONDAY);
        makeDayIfMissing(load.customerId(), day);
        makeWeekIfMissing(load.customerId(), weekStart);

        CustomerWindow window = readWindow(load.customerId(), day, weekStart);
        boolean accepted = allowed(window, load.amount());

        if (accepted) {
            addAccepted(load, day, weekStart);
        }

        remember(load);
        return new LoadDecision(load.id(), load.customerId(), accepted);
    }

    private boolean allowed(CustomerWindow window, BigDecimal amount) {
        return window.dayLoadCount() < DAILY_LOAD_CEILING
                && window.dayTotal().add(amount).compareTo(DAILY_CEILING) <= 0
                && window.weekTotal().add(amount).compareTo(WEEKLY_CEILING) <= 0;
    }

    private boolean alreadySeen(FundLoad load) {
        Integer count = jdbc.queryForObject(
                "select count(*) from seen_load where customer_id = ? and load_id = ?",
                Integer.class,
                load.customerId(), load.id());
        return count != null && count > 0;
    }

    private void makeDayIfMissing(String customerId, LocalDate day) {
        jdbc.update(
                """
                insert into customer_day (customer_id, load_date, day_total, day_load_count)
                select ?, ?, 0.00, 0
                where not exists (
                    select 1
                    from customer_day
                    where customer_id = ? and load_date = ?
                )
                """,
                customerId, day, customerId, day);
    }

    private void makeWeekIfMissing(String customerId, LocalDate weekStart) {
        jdbc.update(
                """
                insert into customer_week (customer_id, week_start, week_total)
                select ?, ?, 0.00
                where not exists (
                    select 1
                    from customer_week
                    where customer_id = ? and week_start = ?
                )
                """,
                customerId, weekStart, customerId, weekStart);
    }

    private CustomerWindow readWindow(String customerId, LocalDate day, LocalDate weekStart) {
        return jdbc.queryForObject(
                """
                select d.customer_id, d.load_date, w.week_start,
                       d.day_total, w.week_total, d.day_load_count
                from customer_day d
                join customer_week w
                  on w.customer_id = d.customer_id
                where d.customer_id = ? and d.load_date = ? and w.week_start = ?
                """,
                (rs, rowNum) -> new CustomerWindow(
                        rs.getString("customer_id"),
                        rs.getDate("load_date").toLocalDate(),
                        rs.getDate("week_start").toLocalDate(),
                        rs.getBigDecimal("day_total"),
                        rs.getBigDecimal("week_total"),
                        rs.getInt("day_load_count")),
                customerId, day, weekStart);
    }

    private void addAccepted(FundLoad load, LocalDate day, LocalDate weekStart) {
        int dayRows = jdbc.update(
                """
                update customer_day
                set day_total = day_total + ?,
                    day_load_count = day_load_count + 1
                where customer_id = ? and load_date = ?
                """,
                load.amount(), load.customerId(), day);

        int weekRows = jdbc.update(
                """
                update customer_week
                set week_total = week_total + ?
                where customer_id = ? and week_start = ?
                """,
                load.amount(), load.customerId(), weekStart);

        if (dayRows != 1 || weekRows != 1) {
            throw new IllegalStateException("Velocity state disappeared while processing " + load.id());
        }
    }

    private void remember(FundLoad load) {
        jdbc.update(
                "insert into seen_load(customer_id, load_id) values (?, ?)",
                load.customerId(), load.id());
    }
}
